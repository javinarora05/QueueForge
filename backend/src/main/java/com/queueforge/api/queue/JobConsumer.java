package com.queueforge.api.queue;

import com.queueforge.api.worker.JobExecutionService;
import com.queueforge.api.worker.WorkerHealthService;
import com.queueforge.api.job.JobService;
import com.queueforge.api.metrics.RelayMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.PendingMessage;
import org.springframework.data.redis.connection.stream.PendingMessages;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.domain.Range;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class JobConsumer implements org.springframework.context.SmartLifecycle {
    private static final Logger log = LoggerFactory.getLogger(JobConsumer.class);

    private final StringRedisTemplate redisTemplate;
    private final ThreadPoolTaskExecutor executor;
    private final JobExecutionService executionService;
    private final WorkerHealthService healthService;
    private final JobService jobService;
    private final RelayMetrics metrics;
    private final String streamKey;
    private final String consumerGroup;
    private final int concurrency;
    private final Duration claimIdleTime;
    private final String instanceId = UUID.randomUUID().toString().substring(0, 8);
    private final AtomicBoolean running = new AtomicBoolean();
    private final AtomicBoolean workersStarted = new AtomicBoolean();
    private final CountDownLatch stopSignal = new CountDownLatch(1);

    public JobConsumer(StringRedisTemplate redisTemplate,
                       ThreadPoolTaskExecutor jobWorkerExecutor,
                       JobExecutionService executionService,
                       WorkerHealthService healthService,
                       JobService jobService,
                       RelayMetrics metrics,
                       @Value("${queueforge.queue.stream-key:queueforge:jobs}") String streamKey,
                       @Value("${queueforge.queue.consumer-group:queueforge-workers}") String consumerGroup,
                       @Value("${queueforge.worker.concurrency:3}") int concurrency,
                       @Value("${queueforge.worker.claim-idle-time:30s}") Duration claimIdleTime) {
        this.redisTemplate = redisTemplate;
        this.executor = jobWorkerExecutor;
        this.executionService = executionService;
        this.healthService = healthService;
        this.jobService = jobService;
        this.metrics = metrics;
        this.streamKey = streamKey;
        this.consumerGroup = consumerGroup;
        this.concurrency = Math.max(1, Math.min(concurrency, 64));
        this.claimIdleTime = claimIdleTime;
    }

    @Override
    public void start() {
        if (running.compareAndSet(false, true)) {
            ensureWorkersStarted();
        }
    }

    @Scheduled(fixedDelayString = "${queueforge.worker.start-retry-ms:2000}")
    public void ensureWorkersStarted() {
        if (!running.get() || workersStarted.get()) {
            return;
        }
        try {
            ensureConsumerGroup();
            if (workersStarted.compareAndSet(false, true)) {
                for (int index = 1; index <= concurrency; index++) {
                    String workerId = "worker-" + instanceId + "-" + index;
                    healthService.register(workerId);
                    executor.execute(() -> consume(workerId));
                }
                log.info("Started Redis consumer group={} stream={} workers={}", consumerGroup, streamKey, concurrency);
            }
        } catch (RuntimeException exception) {
            log.warn("Redis consumer group is not ready; retrying initialization", exception);
        }
    }

    private synchronized void ensureConsumerGroup() {
        StreamOperations<String, String, String> streams = redisTemplate.opsForStream();
        try {
            streams.createGroup(streamKey, ReadOffset.from("0-0"), consumerGroup);
            log.info("Created Redis consumer group={} stream={}", consumerGroup, streamKey);
        } catch (RuntimeException exception) {
            if (isBusyGroup(exception)) {
                return;
            }
            // Redis requires a stream key to exist before XGROUP CREATE on older Redis versions.
            streams.add(streamKey, Map.of("eventType", "STREAM_INIT", "jobId", "", "payload", ""));
            streams.createGroup(streamKey, ReadOffset.from("0-0"), consumerGroup);
            log.info("Initialized Redis stream and consumer group={} stream={}", consumerGroup, streamKey);
        }
    }

    private boolean isBusyGroup(RuntimeException exception) {
        String message = exception.getMessage();
        return StringUtils.hasText(message) && message.toUpperCase().contains("BUSYGROUP");
    }

    private void consume(String workerId) {
        Consumer consumer = Consumer.from(consumerGroup, workerId);
        StreamOperations<String, String, String> streams = redisTemplate.opsForStream();
        try {
            while (running.get()) {
                try {
                    List<MapRecord<String, String, String>> records = streams.read(
                            consumer,
                            StreamReadOptions.empty().count(1).block(Duration.ofSeconds(1)),
                            StreamOffset.create(streamKey, ReadOffset.lastConsumed()));
                    if (records != null) {
                        records.forEach(record -> processRecord(record, workerId));
                    }
                } catch (RuntimeException exception) {
                    if (running.get()) {
                        metrics.workerFailure();
                        log.warn("Worker read failed workerId={}; waiting before retry", workerId, exception);
                        stopSignal.await(2, TimeUnit.SECONDS);
                    }
                }
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } finally {
            healthService.unregister(workerId);
            log.info("Worker stopped workerId={}", workerId);
        }
    }

    private void processRecord(MapRecord<String, String, String> record, String workerId) {
        healthService.markConsumed(workerId);
        String eventType = record.getValue().get("eventType");
        if ("STREAM_INIT".equals(eventType)) {
            acknowledge(record, workerId);
            return;
        }

        String jobIdValue = record.getValue().get("jobId");
        if (!StringUtils.hasText(jobIdValue)) {
            log.warn("Discarding malformed Redis message without jobId messageId={}", record.getId());
            acknowledge(record, workerId);
            return;
        }
        try {
            JobExecutionService.ExecutionResult result = executionService.execute(UUID.fromString(jobIdValue), workerId);
            if (result != JobExecutionService.ExecutionResult.NOT_DURABLE) {
                acknowledge(record, workerId);
            } else {
                log.warn("Leaving Redis message pending because outcome was not durable jobId={} workerId={}", jobIdValue, workerId);
            }
        } catch (RuntimeException exception) {
            metrics.workerFailure();
            log.error("Unexpected worker error; leaving message pending jobId={} workerId={}", jobIdValue, workerId, exception);
        }
    }

    private void acknowledge(MapRecord<String, String, String> record, String workerId) {
        redisTemplate.opsForStream().acknowledge(streamKey, consumerGroup, record.getId());
        log.debug("Message acknowledged messageId={} workerId={}", record.getId(), workerId);
    }

    @Scheduled(fixedDelayString = "${queueforge.worker.recovery-interval-ms:10000}", initialDelayString = "${queueforge.worker.recovery-initial-delay-ms:10000}")
    public void recoverPendingMessages() {
        if (!running.get() || !workersStarted.get()) {
            return;
        }
        try {
            int requeued = jobService.requeueExpiredLeases();
            if (requeued > 0) {
                log.warn("Requeued stale processing jobs count={}", requeued);
            }
            PendingMessages pending = redisTemplate.opsForStream().pending(streamKey, consumerGroup, Range.unbounded(), 100);
            List<RecordId> staleIds = new ArrayList<>();
            for (PendingMessage message : pending) {
                if (message.getElapsedTimeSinceLastDelivery().compareTo(claimIdleTime) >= 0) {
                    staleIds.add(message.getId());
                }
                if (staleIds.size() == 100) {
                    break;
                }
            }
            if (staleIds.isEmpty()) {
                return;
            }

            String recoveryWorkerId = "recovery-" + instanceId;
            List<MapRecord<String, Object, Object>> claimed = redisTemplate.opsForStream().claim(
                    streamKey, consumerGroup, recoveryWorkerId, claimIdleTime,
                    staleIds.toArray(new RecordId[0]));
            for (MapRecord<String, Object, Object> record : claimed) {
                healthService.markRecovered();
                @SuppressWarnings("unchecked")
                MapRecord<String, String, String> typedRecord = (MapRecord<String, String, String>) (MapRecord<?, ?, ?>) record;
                processRecord(typedRecord, recoveryWorkerId);
            }
            log.info("Recovered pending Redis messages count={}", claimed.size());
        } catch (RuntimeException exception) {
            log.warn("Pending message recovery failed", exception);
        }
    }

    @Override
    public void stop() {
        if (running.compareAndSet(true, false)) {
            stopSignal.countDown();
            workersStarted.set(false);
            executor.shutdown();
        }
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    @Override
    public boolean isAutoStartup() {
        return true;
    }

    @Override
    public int getPhase() {
        return Integer.MAX_VALUE - 100;
    }
}
