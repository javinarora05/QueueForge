package com.queueforge.api.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import com.queueforge.api.metrics.RelayMetrics;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;

@Component
public class WebhookDeliveryWorker {
    private static final Logger log = LoggerFactory.getLogger(WebhookDeliveryWorker.class);
    private final WebhookDeliveryRepository deliveryRepository;
    private final WebhookDeliveryAttemptRepository attemptRepository;
    private final WebhookEndpointRepository endpointRepository;
    private final WebhookService webhookService;
    private final ObjectMapper objectMapper;
    private final ThreadPoolTaskExecutor executor;
    private final HttpClient httpClient;
    private final int batchSize;
    private final Duration staleAfter;
    private final Duration requestTimeout;
    private final TransactionTemplate transactions;
    private final RelayMetrics metrics;
    private final String workerId = "webhook-" + UUID.randomUUID();
    private final Set<UUID> scheduledDeliveries = ConcurrentHashMap.newKeySet();

    public WebhookDeliveryWorker(WebhookDeliveryRepository deliveryRepository, WebhookDeliveryAttemptRepository attemptRepository,
                                 WebhookEndpointRepository endpointRepository, WebhookService webhookService, ObjectMapper objectMapper,
                                 @Qualifier("webhookDeliveryExecutor") ThreadPoolTaskExecutor executor,
                                 @Value("${queueforge.webhook.request-timeout:10s}") Duration timeout,
                                 @Value("${queueforge.webhook.batch-size:25}") int batchSize,
                                 @Value("${queueforge.webhook.stale-after:2m}") Duration staleAfter,
                                 PlatformTransactionManager transactionManager, RelayMetrics metrics) {
        this.deliveryRepository = deliveryRepository; this.attemptRepository = attemptRepository; this.endpointRepository = endpointRepository;
        this.webhookService = webhookService; this.objectMapper = objectMapper; this.executor = executor;
        this.httpClient = HttpClient.newBuilder().connectTimeout(timeout).followRedirects(HttpClient.Redirect.NEVER).build();
        this.requestTimeout = timeout;
        this.batchSize = Math.max(1, Math.min(batchSize, 100)); this.staleAfter = staleAfter;
        this.transactions = new TransactionTemplate(transactionManager);
        this.metrics = metrics;
    }

    @Scheduled(fixedDelayString = "${queueforge.webhook.poll-delay-ms:500}")
    public void dispatchDue() {
        recoverStale();
        Instant now = Instant.now();
        if (executor.getActiveCount() >= executor.getMaxPoolSize()
                && executor.getQueueSize() >= executor.getQueueCapacity()) return;
        for (UUID id : deliveryRepository.findDueIds(now, org.springframework.data.domain.PageRequest.of(0, batchSize))) {
            if (!scheduledDeliveries.add(id)) continue;
            try {
                if (executor.getQueueSize() >= executor.getQueueCapacity()
                        && executor.getActiveCount() >= executor.getMaxPoolSize()) {
                    scheduledDeliveries.remove(id);
                    break;
                }
                executor.execute(() -> {
                    try {
                        deliver(id);
                    } finally {
                        scheduledDeliveries.remove(id);
                    }
                });
            } catch (RejectedExecutionException exception) {
                scheduledDeliveries.remove(id);
                log.warn("Webhook delivery executor is saturated; delivery remains durable deliveryId={}", id);
                break;
            }
        }
    }

    protected void recoverStale() {
        transactions.executeWithoutResult(status -> {
            Instant now = Instant.now();
            Instant staleBefore = now.minus(staleAfter);
            deliveryRepository.recoverStaleForRetry(staleBefore, now, "Delivery worker lease expired");
            deliveryRepository.recoverStaleExhausted(staleBefore, now, "Delivery worker lease expired after maximum attempts");
        });
    }

    public void deliver(UUID deliveryId) {
        DeliveryContext context = claim(deliveryId);
        if (context == null) return;
        Instant deliveryStarted = Instant.now();
        try {
            if (context.endpoint().getStatus() != WebhookEndpoint.Status.ACTIVE) {
                finish(context, 0, false, false, "Webhook endpoint is disabled");
                return;
            }
            webhookService.ssrfProtection().validate(context.endpoint().getTargetUrl());
            String body = objectMapper.writeValueAsString(context.delivery().getPayload());
            long timestamp = Instant.now().getEpochSecond();
            HttpRequest request = HttpRequest.newBuilder(URI.create(context.endpoint().getTargetUrl()))
                    .timeout(requestTimeout).header("Content-Type", "application/json")
                    .header("User-Agent", "QueueForge-Webhook/1.0")
                    .header("X-QueueForge-Event", context.delivery().getEventType())
                    .header("X-QueueForge-Delivery", context.delivery().getId().toString())
                    .header("X-QueueForge-Timestamp", Long.toString(timestamp))
                    .header("X-QueueForge-Signature", signature(context.endpoint(), timestamp, body))
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            // Resolve and reject unsafe addresses again immediately before opening the connection.
            // Network-level egress policy is still required to close the residual DNS-rebinding race.
            webhookService.ssrfProtection().validate(context.endpoint().getTargetUrl());
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            boolean success = response.statusCode() >= 200 && response.statusCode() < 300;
            boolean retryable = response.statusCode() == 408 || response.statusCode() == 429 || response.statusCode() >= 500;
            metrics.webhookDeliveryDuration().record(Duration.between(deliveryStarted, Instant.now()));
            metrics.webhookDelivery();
            if (!success) metrics.webhookFailure();
            finish(context, response.statusCode(), success, retryable, success ? null : "Webhook returned HTTP " + response.statusCode());
            if (!success && retryable) metrics.webhookRetry();
        } catch (Exception exception) {
            metrics.webhookDeliveryDuration().record(Duration.between(deliveryStarted, Instant.now()));
            metrics.webhookDelivery(); metrics.webhookFailure();
            finish(context, 0, false, true, truncate(exception.getMessage()));
            metrics.webhookRetry();
        }
    }

    protected DeliveryContext claim(UUID id) {
        return transactions.execute(status -> {
            Instant now = Instant.now();
            if (deliveryRepository.claim(id, workerId, now) != 1) return null;
            WebhookDelivery delivery = deliveryRepository.findById(id).orElseThrow();
            WebhookEndpoint endpoint = endpointRepository.findById(delivery.getEndpointId()).orElseThrow();
            WebhookDeliveryAttempt attempt = attemptRepository.save(new WebhookDeliveryAttempt(UUID.randomUUID(), id, delivery.getAttemptCount(), now));
            return new DeliveryContext(delivery, endpoint, attempt);
        });
    }

    protected void finish(DeliveryContext context, int responseStatus, boolean success, boolean retryable, String error) {
        transactions.executeWithoutResult(status -> {
            Instant finished = Instant.now();
            context.attempt().finish(finished, responseStatus == 0 ? 0 : responseStatus, success ? null : "WebhookDeliveryException", error, retryable);
            attemptRepository.save(context.attempt());
            if (success) {
                deliveryRepository.markSucceeded(context.delivery().getId(), workerId, finished, responseStatus);
                endpointRepository.findById(context.endpoint().getId()).ifPresent(endpoint -> endpoint.markDelivered(finished));
            } else if (retryable && context.delivery().getAttemptCount() < context.delivery().getMaxAttempts()) {
                deliveryRepository.scheduleRetry(context.delivery().getId(), workerId,
                        finished.plus(webhookService.retryPolicy().nextDelay(context.delivery().getAttemptCount())), error);
            } else {
                deliveryRepository.markFailed(context.delivery().getId(), workerId, finished, responseStatus == 0 ? null : responseStatus, error);
            }
            log.info("Webhook delivery finished deliveryId={} endpointId={} attempt={} success={} retryable={}",
                    context.delivery().getId(), context.endpoint().getId(), context.delivery().getAttemptCount(), success, retryable);
        });
    }

    private String signature(WebhookEndpoint endpoint, long timestamp, String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(webhookService.decryptSecret(endpoint).getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return "t=" + timestamp + ",v1=" + HexFormat.of().formatHex(mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8)));
    }

    private String truncate(String message) {
        if (message == null || message.isBlank()) return "Webhook request failed";
        return message.length() <= 2000 ? message : message.substring(0, 2000);
    }

    private record DeliveryContext(WebhookDelivery delivery, WebhookEndpoint endpoint, WebhookDeliveryAttempt attempt) {}
}
