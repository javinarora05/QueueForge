package com.queueforge.api.queue;

import com.queueforge.api.worker.WorkerHealthService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.connection.stream.PendingMessagesSummary;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/queue")
public class QueueController {
    private final StringRedisTemplate redisTemplate;
    private final WorkerHealthService healthService;
    private final String streamKey;
    private final String consumerGroup;

    public QueueController(StringRedisTemplate redisTemplate,
                           WorkerHealthService healthService,
                           @Value("${queueforge.queue.stream-key:queueforge:jobs}") String streamKey,
                           @Value("${queueforge.queue.consumer-group:queueforge-workers}") String consumerGroup) {
        this.redisTemplate = redisTemplate;
        this.healthService = healthService;
        this.streamKey = streamKey;
        this.consumerGroup = consumerGroup;
    }

    @GetMapping("/stats")
    public QueueStatsResponse stats() {
        Long length = redisTemplate.opsForStream().size(streamKey);
        PendingMessagesSummary pending = redisTemplate.opsForStream().pending(streamKey, consumerGroup);
        WorkerHealthService.Metrics metrics = healthService.metrics();
        return new QueueStatsResponse(streamKey, consumerGroup, length == null ? 0 : length,
                pending == null ? 0 : pending.getTotalPendingMessages(),
                healthService.activeWorkerCount(), metrics.consumed(), metrics.completed(),
                metrics.failed(), metrics.recovered());
    }
}
