package com.queueforge.api.metrics;

import com.queueforge.api.job.JobRepository;
import com.queueforge.api.job.JobStatus;
import com.queueforge.api.outbox.OutboxEvent;
import com.queueforge.api.outbox.OutboxEventRepository;
import com.queueforge.api.webhook.WebhookDelivery;
import com.queueforge.api.webhook.WebhookDeliveryRepository;
import com.queueforge.api.worker.WorkerHealthService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.stream.PendingMessagesSummary;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class MetricsRefreshScheduler {
    private final RelayMetrics metrics;
    private final JobRepository jobRepository;
    private final OutboxEventRepository outboxRepository;
    private final WebhookDeliveryRepository deliveryRepository;
    private final WorkerHealthService workerHealth;
    private final StringRedisTemplate redis;
    private final String streamKey;
    private final String consumerGroup;

    public MetricsRefreshScheduler(RelayMetrics metrics, JobRepository jobRepository, OutboxEventRepository outboxRepository,
                                   WebhookDeliveryRepository deliveryRepository, WorkerHealthService workerHealth,
                                   StringRedisTemplate redis,
                                   @Value("${queueforge.queue.stream-key:queueforge:jobs}") String streamKey,
                                   @Value("${queueforge.queue.consumer-group:queueforge-workers}") String consumerGroup) {
        this.metrics = metrics; this.jobRepository = jobRepository; this.outboxRepository = outboxRepository;
        this.deliveryRepository = deliveryRepository; this.workerHealth = workerHealth; this.redis = redis;
        this.streamKey = streamKey; this.consumerGroup = consumerGroup;
    }

    @Scheduled(fixedDelayString = "${queueforge.observability.metrics-refresh-ms:5000}")
    public void refresh() {
        metrics.setActiveWorkers(workerHealth.activeWorkerCount());
        metrics.setQueueDepth(safe(() -> redis.opsForStream().size(streamKey)));
        metrics.setQueuePending(safe(() -> {
            PendingMessagesSummary summary = redis.opsForStream().pending(streamKey, consumerGroup);
            return summary == null ? 0L : summary.getTotalPendingMessages();
        }));
        metrics.setOutboxPending(outboxRepository.countByStatus(OutboxEvent.Status.PENDING));
        metrics.setWebhookPending(deliveryRepository.countByStatus(WebhookDelivery.Status.PENDING)
                + deliveryRepository.countByStatus(WebhookDelivery.Status.RETRY_SCHEDULED)
                + deliveryRepository.countByStatus(WebhookDelivery.Status.PROCESSING));
        metrics.setDlqSize(jobRepository.countByStatus(JobStatus.DEAD));
    }

    private long safe(java.util.function.Supplier<Long> operation) {
        try { Long value = operation.get(); return value == null ? 0L : value; }
        catch (RuntimeException ignored) { return 0L; }
    }
}
