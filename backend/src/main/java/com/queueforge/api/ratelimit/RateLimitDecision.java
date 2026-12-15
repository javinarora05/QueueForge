package com.queueforge.api.ratelimit;

public record RateLimitDecision(boolean allowed, long limit, long remaining, long resetEpochSeconds,
                                long retryAfterSeconds) {
}
