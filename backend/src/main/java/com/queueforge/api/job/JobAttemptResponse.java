package com.queueforge.api.job;

import java.time.Instant;
import java.util.UUID;

public record JobAttemptResponse(UUID id, UUID jobId, int attemptNumber, String workerId,
                                 Instant startedAt, Instant finishedAt, Long durationMs,
                                 JobAttempt.Outcome outcome, String errorType, String errorMessage,
                                 Boolean retryable) {
    public static JobAttemptResponse from(JobAttempt attempt) {
        return new JobAttemptResponse(attempt.getId(), attempt.getJobId(), attempt.getAttemptNumber(),
                attempt.getWorkerId(), attempt.getStartedAt(), attempt.getFinishedAt(), attempt.getDurationMs(),
                attempt.getOutcome(), attempt.getErrorType(), attempt.getErrorMessage(), attempt.getRetryable());
    }
}
