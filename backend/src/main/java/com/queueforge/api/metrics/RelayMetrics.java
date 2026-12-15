package com.queueforge.api.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class RelayMetrics {
    private final Counter jobsSubmitted;
    private final Counter jobsCompleted;
    private final Counter jobsFailed;
    private final Counter jobsDead;
    private final Counter jobsRetried;
    private final Counter workerFailures;
    private final Counter outboxPublishFailures;
    private final Counter webhookDeliveries;
    private final Counter webhookFailures;
    private final Counter webhookRetries;
    private final Counter rateLimitRejections;
    private final Counter authenticationFailures;
    private final Timer jobExecutionDuration;
    private final Timer jobQueueWait;
    private final Timer webhookDeliveryDuration;
    private final AtomicInteger jobsProcessing = new AtomicInteger();
    private final AtomicInteger activeWorkers = new AtomicInteger();
    private final AtomicLong queueDepth = new AtomicLong();
    private final AtomicLong queuePending = new AtomicLong();
    private final AtomicLong outboxPending = new AtomicLong();
    private final AtomicLong webhookPending = new AtomicLong();
    private final AtomicLong dlqSize = new AtomicLong();

    public RelayMetrics(MeterRegistry registry) {
        jobsSubmitted = counter(registry, "relay.jobs.submitted", "Jobs accepted by the API");
        jobsCompleted = counter(registry, "relay.jobs.completed", "Jobs completed");
        jobsFailed = counter(registry, "relay.jobs.failed", "Job attempts failed");
        jobsDead = counter(registry, "relay.jobs.dead", "Jobs moved to the DLQ");
        jobsRetried = counter(registry, "relay.jobs.retried", "Jobs scheduled for retry");
        workerFailures = counter(registry, "relay.worker.failures", "Worker processing failures");
        outboxPublishFailures = counter(registry, "relay.outbox.publish.failures", "Outbox publication failures");
        webhookDeliveries = counter(registry, "relay.webhook.deliveries", "Webhook delivery attempts completed");
        webhookFailures = counter(registry, "relay.webhook.delivery.failures", "Webhook deliveries failed");
        webhookRetries = counter(registry, "relay.webhook.retries", "Webhook deliveries retried");
        rateLimitRejections = counter(registry, "relay.api.rate.limit.rejections", "Rate limited API requests");
        authenticationFailures = counter(registry, "relay.api.authentication.failures", "Rejected API credentials");
        jobExecutionDuration = timer(registry, "relay.job.execution.duration", "Job execution duration");
        jobQueueWait = timer(registry, "relay.job.queue.wait", "Time from submission until processing");
        webhookDeliveryDuration = timer(registry, "relay.webhook.delivery.duration", "Webhook HTTP duration");
        Gauge.builder("relay.jobs.processing", jobsProcessing, AtomicInteger::get).register(registry);
        Gauge.builder("relay.active.workers", activeWorkers, AtomicInteger::get).register(registry);
        Gauge.builder("relay.queue.depth", queueDepth, AtomicLong::get).register(registry);
        Gauge.builder("relay.queue.pending.messages", queuePending, AtomicLong::get).register(registry);
        Gauge.builder("relay.outbox.pending", outboxPending, AtomicLong::get).register(registry);
        Gauge.builder("relay.webhook.pending.deliveries", webhookPending, AtomicLong::get).register(registry);
        Gauge.builder("relay.dlq.size", dlqSize, AtomicLong::get).register(registry);
    }

    private Counter counter(MeterRegistry registry, String name, String description) {
        return Counter.builder(name).description(description).register(registry);
    }
    private Timer timer(MeterRegistry registry, String name, String description) {
        return Timer.builder(name).description(description).publishPercentiles(0.5, 0.95, 0.99)
                .serviceLevelObjectives(Duration.ofMillis(100), Duration.ofMillis(500), Duration.ofSeconds(1), Duration.ofSeconds(5)).register(registry);
    }

    public void jobSubmitted() { jobsSubmitted.increment(); }
    public void jobCompleted() { jobsCompleted.increment(); }
    public void jobFailed() { jobsFailed.increment(); }
    public void jobDead() { jobsDead.increment(); }
    public void jobRetried() { jobsRetried.increment(); }
    public void workerFailure() { workerFailures.increment(); }
    public void outboxPublishFailure() { outboxPublishFailures.increment(); }
    public void webhookDelivery() { webhookDeliveries.increment(); }
    public void webhookFailure() { webhookFailures.increment(); }
    public void webhookRetry() { webhookRetries.increment(); }
    public void rateLimitRejected() { rateLimitRejections.increment(); }
    public void authenticationFailure() { authenticationFailures.increment(); }
    public Counter jobsSubmittedCounter() { return jobsSubmitted; }
    public Timer jobExecutionDuration() { return jobExecutionDuration; }
    public Timer jobQueueWait() { return jobQueueWait; }
    public Timer webhookDeliveryDuration() { return webhookDeliveryDuration; }
    public Snapshot snapshot() {
        return new Snapshot(jobsSubmitted.count(), jobsCompleted.count(), jobsFailed.count(), jobsDead.count(), jobsRetried.count(),
                jobsProcessing.get(), activeWorkers.get(), queueDepth.get(), queuePending.get(), outboxPending.get(), webhookPending.get(), dlqSize.get(),
                jobExecutionDuration.count(), jobExecutionDuration.mean(java.util.concurrent.TimeUnit.MILLISECONDS), webhookDeliveries.count(), webhookFailures.count());
    }
    public void processingStarted() { jobsProcessing.incrementAndGet(); }
    public void processingFinished() { jobsProcessing.updateAndGet(value -> Math.max(0, value - 1)); }
    public void setActiveWorkers(long value) { activeWorkers.set((int) value); }
    public void setQueueDepth(long value) { queueDepth.set(value); }
    public void setQueuePending(long value) { queuePending.set(value); }
    public void setOutboxPending(long value) { outboxPending.set(value); }
    public void setWebhookPending(long value) { webhookPending.set(value); }
    public void setDlqSize(long value) { dlqSize.set(value); }

    public record Snapshot(double submitted, double completed, double failed, double dead, double retried,
                           int processing, int activeWorkers, long queueDepth, long queuePending, long outboxPending,
                           long webhookPending, long dlqSize, long executionCount, double averageExecutionMillis,
                           double webhookDeliveries, double webhookFailures) {}
}
