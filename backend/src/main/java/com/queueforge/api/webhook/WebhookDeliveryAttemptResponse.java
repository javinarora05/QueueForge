package com.queueforge.api.webhook;

import java.time.Instant;
import java.util.UUID;

public record WebhookDeliveryAttemptResponse(UUID id, int attemptNumber, Instant startedAt, Instant finishedAt,
                                             Long durationMs, Integer responseStatus, String errorType,
                                             String errorMessage, boolean retryable) {
    public static WebhookDeliveryAttemptResponse from(WebhookDeliveryAttempt a) {
        return new WebhookDeliveryAttemptResponse(a.getId(), a.getAttemptNumber(), a.getStartedAt(), a.getFinishedAt(),
                a.getDurationMs(), a.getResponseStatus(), a.getErrorType(), a.getErrorMessage(), a.isRetryable());
    }
}
