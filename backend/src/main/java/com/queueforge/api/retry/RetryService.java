package com.queueforge.api.retry;

import com.queueforge.api.job.Job;
import com.queueforge.api.job.JobAttemptRepository;
import com.queueforge.api.job.JobRepository;
import com.queueforge.api.job.JobService;
import com.queueforge.api.webhook.WebhookService;
import com.queueforge.api.metrics.RelayMetrics;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Service
public class RetryService {
    private final JobRepository jobRepository;
    private final JobAttemptRepository attemptRepository;
    private final RetryPolicy retryPolicy;
    private final WebhookService webhookService;
    private final RelayMetrics metrics;

    public RetryService(JobRepository jobRepository, JobAttemptRepository attemptRepository,
                        RetryPolicy retryPolicy) {
        this(jobRepository, attemptRepository, retryPolicy, null, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public RetryService(JobRepository jobRepository, JobAttemptRepository attemptRepository,
                        RetryPolicy retryPolicy, WebhookService webhookService) {
        this(jobRepository, attemptRepository, retryPolicy, webhookService, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public RetryService(JobRepository jobRepository, JobAttemptRepository attemptRepository,
                        RetryPolicy retryPolicy, WebhookService webhookService, RelayMetrics metrics) {
        this.jobRepository = jobRepository;
        this.attemptRepository = attemptRepository;
        this.retryPolicy = retryPolicy;
        this.webhookService = webhookService;
        this.metrics = metrics;
    }

    @Transactional
    public FailureResult handleFailure(JobService.ClaimedJob claimedJob, Throwable failure) {
        Job job = claimedJob.job();
        Instant finishedAt = Instant.now();
        boolean retryable = isRetryable(failure);
        String errorType = failure.getClass().getName();
        String errorMessage = truncate(failure.getMessage());
        long durationMs = Duration.between(claimedJob.attempt().getStartedAt(), finishedAt).toMillis();

        if (metrics != null) metrics.jobFailed();

        boolean canRetry = retryable && claimedJob.attempt().getAttemptNumber() < job.getMaxAttempts();
        if (canRetry) {
            Duration delay = retryPolicy.nextDelay(claimedJob.attempt().getAttemptNumber());
            Instant nextRetryAt = finishedAt.plus(delay);
            if (jobRepository.scheduleRetry(job.getId(), claimedJob.attempt().getWorkerId(), claimedJob.leaseToken(), nextRetryAt,
                    errorMessage, finishedAt) != 1) {
                throw new IllegalStateException("Job ownership was lost while scheduling retry " + job.getId());
            }
            markFailedAttempt(claimedJob, finishedAt, durationMs, errorType, errorMessage, retryable);
            if (webhookService != null && job.getTenantId() != null) webhookService.enqueueJobEvent(job, "job.retry_scheduled");
            if (metrics != null) metrics.jobRetried();
            return new FailureResult(true, false, nextRetryAt);
        }

        if (jobRepository.markDead(job.getId(), claimedJob.attempt().getWorkerId(), claimedJob.leaseToken(), errorMessage, finishedAt) != 1) {
            throw new IllegalStateException("Job ownership was lost while moving job to DLQ " + job.getId());
        }
        markFailedAttempt(claimedJob, finishedAt, durationMs, errorType, errorMessage, retryable);
        if (webhookService != null && job.getTenantId() != null) webhookService.enqueueJobEvent(job, "job.dead");
        if (metrics != null) metrics.jobDead();
        return new FailureResult(true, true, null);
    }

    private void markFailedAttempt(JobService.ClaimedJob claimedJob, Instant finishedAt, long durationMs,
                                   String errorType, String errorMessage, boolean retryable) {
        if (attemptRepository.markFailed(claimedJob.attempt().getId(), finishedAt, durationMs,
                errorType, errorMessage, retryable) != 1) {
            throw new IllegalStateException("Unable to persist failed attempt " + claimedJob.attempt().getId());
        }
    }

    private boolean isRetryable(Throwable failure) {
        if (failure instanceof PermanentJobException) {
            return false;
        }
        return true;
    }

    private String truncate(String message) {
        if (message == null || message.isBlank()) {
            return "Job execution failed without an error message";
        }
        return message.length() <= 2000 ? message : message.substring(0, 2000);
    }

    public record FailureResult(boolean durable, boolean dead, Instant nextRetryAt) {}
}
