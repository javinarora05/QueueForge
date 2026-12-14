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

import java.util.Optional;
import java.util.UUID;

@Service
public class JobExecutionService {
    private static final Logger log = LoggerFactory.getLogger(JobExecutionService.class);

    private final JobService jobService;
    private final JobHandlerRegistry handlerRegistry;
    private final WorkerHealthService healthService;
    private final MeterRegistry meterRegistry;
    private final RetryService retryService;

    public JobExecutionService(JobService jobService, JobHandlerRegistry handlerRegistry,
                               WorkerHealthService healthService, MeterRegistry meterRegistry,
                               RetryService retryService) {
        this.jobService = jobService;
        this.handlerRegistry = handlerRegistry;
        this.healthService = healthService;
        this.meterRegistry = meterRegistry;
        this.retryService = retryService;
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
        try {
            JobHandler handler = handlerRegistry.find(job.getType());
            if (handler == null) {
                throw new PermanentJobException("Unknown job type: " + job.getType());
            }
            handler.execute(job);
            if (!jobService.complete(claimedJob)) {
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
            healthService.stopProcessingTimer(processingTimer);
        }
    }

    public enum ExecutionResult { DURABLY_FINISHED, SKIPPED, NOT_DURABLE }
}
