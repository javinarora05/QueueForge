package com.queueforge.api.worker;

import com.queueforge.api.handler.JobHandler;
import com.queueforge.api.handler.JobHandlerRegistry;
import com.queueforge.api.job.Job;
import com.queueforge.api.job.JobService;
import com.queueforge.api.retry.PermanentJobException;
import com.queueforge.api.retry.RetryService;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;

import java.util.Optional;
import java.util.UUID;
import java.time.Duration;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class JobExecutionService {
    private static final Logger log = LoggerFactory.getLogger(JobExecutionService.class);

    private final JobService jobService;
    private final JobHandlerRegistry handlerRegistry;
    private final WorkerHealthService healthService;
    private final MeterRegistry meterRegistry;
    private final RetryService retryService;
    private final ScheduledExecutorService leaseScheduler;
    private final Duration leaseDuration;

    @Autowired
    public JobExecutionService(JobService jobService, JobHandlerRegistry handlerRegistry,
                               WorkerHealthService healthService, MeterRegistry meterRegistry,
                               RetryService retryService, ScheduledExecutorService leaseScheduler,
                               @Value("${queueforge.worker.claim-idle-time:30s}") Duration leaseDuration) {
        this.jobService = jobService;
        this.handlerRegistry = handlerRegistry;
        this.healthService = healthService;
        this.meterRegistry = meterRegistry;
        this.retryService = retryService;
        this.leaseScheduler = leaseScheduler;
        this.leaseDuration = leaseDuration;
    }

    public JobExecutionService(JobService jobService, JobHandlerRegistry handlerRegistry,
                               WorkerHealthService healthService, MeterRegistry meterRegistry,
                               RetryService retryService) {
        this(jobService, handlerRegistry, healthService, meterRegistry, retryService, null, Duration.ofSeconds(30));
    }

    public ExecutionResult execute(UUID jobId, String workerId) {
        Optional<JobService.ClaimedJob> claimed = jobService.claim(jobId, workerId);
        if (claimed.isEmpty()) {
            log.debug("Job {} was already claimed or completed; worker={}", jobId, workerId);
            return ExecutionResult.SKIPPED;
        }

        JobService.ClaimedJob claimedJob = claimed.get();
        Job job = claimedJob.job();
        healthService.markStarted(workerId);
        Timer.Sample processingTimer = healthService.startProcessingTimer(meterRegistry);
        AtomicBoolean leaseLost = new AtomicBoolean(false);
        ScheduledFuture<?> renewal = scheduleRenewal(claimedJob, leaseLost);
        try {
            JobHandler handler = handlerRegistry.find(job.getType());
            if (handler == null) {
                throw new PermanentJobException("Unknown job type: " + job.getType());
            }
            handler.execute(job);
            if (leaseLost.get() || !jobService.complete(claimedJob)) {
                log.warn("Job {} completed by handler but ownership was lost; worker={}", jobId, workerId);
                return ExecutionResult.NOT_DURABLE;
            }
            healthService.markCompleted(workerId);
            log.info("Job execution completed jobId={} workerId={}", jobId, workerId);
            return ExecutionResult.DURABLY_FINISHED;
        } catch (Exception exception) {
            RetryService.FailureResult failureResult = retryService.handleFailure(claimedJob, exception);
            healthService.markFailed(workerId);
            log.warn("Job execution failed jobId={} workerId={} retryable={} dead={} nextRetryAt={}",
                    jobId, workerId, !failureResult.dead(), failureResult.dead(), failureResult.nextRetryAt());
            return ExecutionResult.DURABLY_FINISHED;
        } finally {
            if (renewal != null) renewal.cancel(false);
            healthService.stopProcessingTimer(processingTimer);
        }
    }

    private ScheduledFuture<?> scheduleRenewal(JobService.ClaimedJob claimedJob, AtomicBoolean leaseLost) {
        if (leaseScheduler == null) return null;
        long intervalMillis = Math.max(100, leaseDuration.toMillis() / 3);
        return leaseScheduler.scheduleAtFixedRate(() -> {
            if (leaseLost.get()) return;
            try {
                if (!jobService.renewLease(claimedJob, java.time.Instant.now())) {
                    leaseLost.set(true);
                    log.warn("Worker lease was lost jobId={} workerId={}", claimedJob.job().getId(), claimedJob.attempt().getWorkerId());
                }
            } catch (RuntimeException exception) {
                leaseLost.set(true);
                log.warn("Worker lease renewal failed jobId={} workerId={}; finalization will be rejected",
                        claimedJob.job().getId(), claimedJob.attempt().getWorkerId(), exception);
            }
        }, intervalMillis, intervalMillis, TimeUnit.MILLISECONDS);
    }

    public enum ExecutionResult { DURABLY_FINISHED, SKIPPED, NOT_DURABLE }

}
