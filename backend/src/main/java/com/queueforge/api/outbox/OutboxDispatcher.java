package com.queueforge.api.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import com.queueforge.api.metrics.RelayMetrics;

@Component
public class OutboxDispatcher {

    private static final Logger log = LoggerFactory.getLogger(OutboxDispatcher.class);

    private final OutboxEventRepository repository;
    private final StringRedisTemplate redisTemplate;
    private final String streamKey;
    private final RelayMetrics metrics;

    public OutboxDispatcher(OutboxEventRepository repository,
                            StringRedisTemplate redisTemplate,
                            @Value("${queueforge.queue.stream-key:queueforge:jobs}") String streamKey,
                            RelayMetrics metrics) {
        this.repository = repository;
        this.redisTemplate = redisTemplate;
        this.streamKey = streamKey;
        this.metrics = metrics;
    }

    @Scheduled(fixedDelayString = "${queueforge.outbox.poll-delay-ms:1000}")
    @Transactional
    public void publishPendingEvents() {
        repository.findPendingBatch(50).forEach(this::publish);
    }

    @Transactional
    protected void publish(OutboxEvent event) {
        try {
            event.markAttempted();
            redisTemplate.opsForStream().add(streamKey, Map.of(
                    "eventId", event.getId().toString(),
                    "jobId", event.getAggregateId().toString(),
                    "eventType", event.getEventType(),
                    "payload", event.getPayload()
            ));
            event.markPublished();
            repository.save(event);
        } catch (RuntimeException exception) {
            metrics.outboxPublishFailure();
            repository.save(event);
            log.warn("Unable to publish outbox event {} to Redis; it will be retried", event.getId(), exception);
        }
    }
}
