package com.queueforge.api.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.queueforge.api.job.Job;
import com.queueforge.api.retry.RetryPolicy;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class WebhookService {
    private final WebhookEndpointRepository endpointRepository;
    private final WebhookDeliveryRepository deliveryRepository;
    private final WebhookDeliveryAttemptRepository attemptRepository;
    private final WebhookSecretCrypto secretCrypto;
    private final SsrfProtection ssrfProtection;
    private final ObjectMapper objectMapper;
    private final RetryPolicy retryPolicy;
    private final WebhookReplayAuditRepository replayAuditRepository;
    private final int defaultMaxAttempts;

    public WebhookService(WebhookEndpointRepository endpointRepository, WebhookDeliveryRepository deliveryRepository,
                          WebhookDeliveryAttemptRepository attemptRepository, WebhookSecretCrypto secretCrypto,
                          SsrfProtection ssrfProtection, ObjectMapper objectMapper, RetryPolicy retryPolicy,
                          @Value("${queueforge.webhook.max-attempts:5}") int defaultMaxAttempts,
                          WebhookReplayAuditRepository replayAuditRepository) {
        this.endpointRepository = endpointRepository;
        this.deliveryRepository = deliveryRepository;
        this.attemptRepository = attemptRepository;
        this.secretCrypto = secretCrypto;
        this.ssrfProtection = ssrfProtection;
        this.objectMapper = objectMapper;
        this.retryPolicy = retryPolicy;
        this.replayAuditRepository = replayAuditRepository;
        this.defaultMaxAttempts = Math.max(1, Math.min(defaultMaxAttempts, 20));
    }

    @Transactional
    public WebhookEndpointResponse create(UUID tenantId, WebhookEndpointRequest request) {
        validateRequest(request.targetUrl(), request.subscribedEvents());
        WebhookEndpoint endpoint = new WebhookEndpoint(UUID.randomUUID(), tenantId, request.name().trim(), request.targetUrl().trim(),
                secretCrypto.encrypt(request.secret()), normalizeEvents(request.subscribedEvents()), safeAttempts(request.maxAttempts()));
        return WebhookEndpointResponse.from(endpointRepository.save(endpoint));
    }

    @Transactional(readOnly = true)
    public List<WebhookEndpointResponse> list(UUID tenantId) {
        return endpointRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream().map(WebhookEndpointResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public WebhookEndpointResponse get(UUID tenantId, UUID endpointId) {
        return WebhookEndpointResponse.from(findEndpoint(tenantId, endpointId));
    }

    @Transactional
    public WebhookEndpointResponse update(UUID tenantId, UUID endpointId, WebhookEndpointUpdateRequest request) {
        validateRequest(request.targetUrl(), request.subscribedEvents());
        WebhookEndpoint endpoint = findEndpoint(tenantId, endpointId);
        endpoint.update(request.name().trim(), request.targetUrl().trim(),
                request.secret() == null || request.secret().isBlank() ? null : secretCrypto.encrypt(request.secret()),
                normalizeEvents(request.subscribedEvents()), Boolean.FALSE.equals(request.active()) ? WebhookEndpoint.Status.DISABLED : WebhookEndpoint.Status.ACTIVE, null);
        return WebhookEndpointResponse.from(endpoint);
    }

    @Transactional
    public boolean disable(UUID tenantId, UUID endpointId) {
        WebhookEndpoint endpoint = findEndpoint(tenantId, endpointId);
        endpoint.update(endpoint.getName(), endpoint.getTargetUrl(), null, endpoint.getSubscribedEvents(), WebhookEndpoint.Status.DISABLED, null);
        return true;
    }

    @Transactional(readOnly = true)
    public List<WebhookDeliveryResponse> deliveries(UUID tenantId, UUID endpointId, int page, int size) {
        findEndpoint(tenantId, endpointId);
        return deliveryRepository.findByEndpointIdOrderByCreatedAtDesc(endpointId, PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100)))
                .stream().map(WebhookDeliveryResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<WebhookDeliveryAttemptResponse> attempts(UUID tenantId, UUID endpointId, UUID deliveryId) {
        findEndpoint(tenantId, endpointId);
        WebhookDelivery delivery = deliveryRepository.findByIdAndTenantId(deliveryId, tenantId)
                .filter(value -> value.getEndpointId().equals(endpointId))
                .orElseThrow(() -> new EntityNotFoundException("Webhook delivery not found: " + deliveryId));
        return attemptRepository.findByDeliveryId(delivery.getId(), Sort.by(Sort.Direction.ASC, "attemptNumber"))
                .stream().map(WebhookDeliveryAttemptResponse::from).toList();
    }

    @Transactional
    public WebhookDeliveryResponse test(UUID tenantId, UUID endpointId) {
        WebhookEndpoint endpoint = findEndpoint(tenantId, endpointId);
        JsonNode payload = testPayload(endpoint);
        WebhookDelivery delivery = new WebhookDelivery(UUID.randomUUID(), tenantId, endpointId, UUID.randomUUID(),
                "webhook.test", payload, endpoint.getMaxAttempts());
        return WebhookDeliveryResponse.from(deliveryRepository.save(delivery));
    }

    @Transactional
    public WebhookDeliveryResponse replay(UUID tenantId, UUID endpointId, UUID deliveryId, UUID actorApiKeyId) {
        WebhookEndpoint endpoint = findEndpoint(tenantId, endpointId);
        WebhookDelivery original = deliveryRepository.findForUpdateByIdAndTenantId(deliveryId, tenantId)
                .filter(value -> value.getEndpointId().equals(endpointId))
                .orElseThrow(() -> new EntityNotFoundException("Webhook delivery not found: " + deliveryId));
        if (original.getStatus() != WebhookDelivery.Status.FAILED) {
            throw new IllegalStateException("Only failed webhook deliveries can be replayed");
        }
        WebhookDelivery replay = deliveryRepository.save(new WebhookDelivery(UUID.randomUUID(), tenantId, endpointId,
                UUID.randomUUID(), original.getEventType(), original.getPayload(), endpoint.getMaxAttempts()));
        replayAuditRepository.save(new WebhookReplayAudit(UUID.randomUUID(), tenantId, original.getId(), replay.getId(),
                actorApiKeyId, java.time.Instant.now(), "CREATED"));
        return WebhookDeliveryResponse.from(replay);
    }

    /** Called after a job reaches a durable state; delivery creation itself is still non-blocking for HTTP consumers. */
    @Transactional
    public void enqueueJobEvent(Job job, String eventType) {
        List<WebhookEndpoint> endpoints = endpointRepository.findByTenantIdAndStatus(job.getTenantId(), WebhookEndpoint.Status.ACTIVE);
        UUID eventId = UUID.randomUUID();
        for (WebhookEndpoint endpoint : endpoints) {
            if (!subscribed(endpoint, eventType)) continue;
            deliveryRepository.save(new WebhookDelivery(UUID.randomUUID(), job.getTenantId(), endpoint.getId(), eventId,
                    eventType, jobPayload(job, eventId, eventType), endpoint.getMaxAttempts()));
        }
    }

    public WebhookEndpoint findEndpoint(UUID tenantId, UUID endpointId) {
        return endpointRepository.findByIdAndTenantId(endpointId, tenantId)
                .orElseThrow(() -> new EntityNotFoundException("Webhook endpoint not found: " + endpointId));
    }

    public String decryptSecret(WebhookEndpoint endpoint) { return secretCrypto.decrypt(endpoint.getSecretCiphertext()); }
    public SsrfProtection ssrfProtection() { return ssrfProtection; }
    public RetryPolicy retryPolicy() { return retryPolicy; }

    private boolean subscribed(WebhookEndpoint endpoint, String eventType) {
        return endpoint.getSubscribedEvents().contains("*") || endpoint.getSubscribedEvents().contains(eventType);
    }

    private JsonNode jobPayload(Job job, UUID eventId, String eventType) {
        ObjectNode event = objectMapper.createObjectNode();
        event.put("eventId", eventId.toString()); event.put("eventType", eventType); event.put("jobId", job.getId().toString());
        event.put("tenantId", job.getTenantId().toString()); event.put("jobType", job.getType()); event.put("status", eventType);
        event.set("payload", job.getPayload()); event.put("occurredAt", java.time.Instant.now().toString());
        if (job.getLastError() != null) event.put("error", job.getLastError());
        return event;
    }

    private JsonNode testPayload(WebhookEndpoint endpoint) {
        ObjectNode event = objectMapper.createObjectNode();
        event.put("eventId", UUID.randomUUID().toString()); event.put("eventType", "webhook.test");
        event.put("endpointId", endpoint.getId().toString()); event.put("occurredAt", java.time.Instant.now().toString());
        event.put("message", "QueueForge webhook test event");
        return event;
    }

    private void validateRequest(String url, Set<String> events) {
        ssrfProtection.validate(url);
        if (events.stream().anyMatch(value -> value == null || value.isBlank() || value.length() > 100)) {
            throw new IllegalArgumentException("Webhook event names must be non-empty and at most 100 characters");
        }
    }

    private Set<String> normalizeEvents(Set<String> events) {
        Set<String> normalized = new LinkedHashSet<>();
        events.forEach(value -> normalized.add(value.trim().toLowerCase()));
        return normalized;
    }

    private int safeAttempts(Integer attempts) {
        return attempts == null ? defaultMaxAttempts : Math.max(1, Math.min(attempts, 20));
    }
}
