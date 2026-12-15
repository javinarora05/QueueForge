package com.queueforge.api.worker;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import com.queueforge.api.metrics.RelayMetrics;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class WorkerHealthService {
    private final Map<String, WorkerState> workers = new ConcurrentHashMap<>();
    private final AtomicLong consumed = new AtomicLong();
    private final AtomicLong completed = new AtomicLong();
    private final AtomicLong failed = new AtomicLong();
    private final AtomicLong recovered = new AtomicLong();
    private final Counter consumedCounter;
    private final Counter completedCounter;
    private final Counter failedCounter;
    private final Counter recoveredCounter;
    private final Timer processingTimer;
    private final RelayMetrics relayMetrics;

    public WorkerHealthService(MeterRegistry meterRegistry) {
        this(meterRegistry, null);
    }

    @Autowired
    public WorkerHealthService(MeterRegistry meterRegistry, RelayMetrics relayMetrics) {
        this.consumedCounter = Counter.builder("queueforge.jobs.consumed").description("Redis stream job messages consumed").register(meterRegistry);
        this.completedCounter = Counter.builder("queueforge.jobs.completed").description("Jobs completed successfully").register(meterRegistry);
        this.failedCounter = Counter.builder("queueforge.jobs.failed").description("Jobs failed permanently for this milestone").register(meterRegistry);
        this.recoveredCounter = Counter.builder("queueforge.jobs.recovered").description("Pending messages reclaimed").register(meterRegistry);
        this.processingTimer = Timer.builder("queueforge.jobs.processing.duration").description("Job processing duration").publishPercentiles(0.5, 0.95).register(meterRegistry);
        this.relayMetrics = relayMetrics;
    }

    public void register(String workerId) {
        workers.put(workerId, new WorkerState(workerId));
    }

    public void unregister(String workerId) {
        workers.remove(workerId);
    }

    public void markConsumed(String workerId) {
        consumed.incrementAndGet();
        consumedCounter.increment();
        WorkerState state = workers.get(workerId);
        if (state != null) {
            state.lastActivity = Instant.now();
        }
    }

    public void markStarted(String workerId) {
        WorkerState state = workers.get(workerId);
        if (state != null) {
            state.inFlight.incrementAndGet();
            state.lastActivity = Instant.now();
            if (relayMetrics != null) relayMetrics.processingStarted();
        }
    }

    public void markCompleted(String workerId) {
        completed.incrementAndGet();
        completedCounter.increment();
        markFinished(workerId);
    }

    public void markFailed(String workerId) {
        failed.incrementAndGet();
        failedCounter.increment();
        markFinished(workerId);
    }

    public void markRecovered() {
        recovered.incrementAndGet();
        recoveredCounter.increment();
    }

    public Timer.Sample startProcessingTimer(MeterRegistry meterRegistry) {
        return Timer.start(meterRegistry);
    }

    public void stopProcessingTimer(Timer.Sample sample) {
        sample.stop(processingTimer);
        if (relayMetrics != null) sample.stop(relayMetrics.jobExecutionDuration());
    }

    public int activeWorkerCount() {
        return workers.size();
    }

    public List<WorkerInfo> workers() {
        return workers.values().stream().map(WorkerState::snapshot).toList();
    }

    public Metrics metrics() {
        return new Metrics(consumed.get(), completed.get(), failed.get(), recovered.get());
    }

    private void markFinished(String workerId) {
        WorkerState state = workers.get(workerId);
        if (state != null) {
            state.inFlight.updateAndGet(value -> Math.max(0, value - 1));
            state.lastActivity = Instant.now();
            if (relayMetrics != null) relayMetrics.processingFinished();
        }
    }

    public record WorkerInfo(String workerId, int inFlight, Instant lastActivity) {}
    public record Metrics(long consumed, long completed, long failed, long recovered) {}

    private static final class WorkerState {
        private final String workerId;
        private final AtomicInteger inFlight = new AtomicInteger();
        private volatile Instant lastActivity = Instant.now();

        private WorkerState(String workerId) {
            this.workerId = workerId;
        }

        private WorkerInfo snapshot() {
            return new WorkerInfo(workerId, inFlight.get(), lastActivity);
        }
    }
}
