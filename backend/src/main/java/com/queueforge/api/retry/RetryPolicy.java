package com.queueforge.api.retry;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

@Component
public class RetryPolicy {
    private final Duration initialDelay;
    private final double multiplier;
    private final Duration maxDelay;
    private final int defaultMaxAttempts;
    private final boolean jitterEnabled;
    private final double jitterRatio;

    public RetryPolicy(@Value("${queueforge.retry.initial-delay:2s}") Duration initialDelay,
                       @Value("${queueforge.retry.backoff-multiplier:2.0}") double multiplier,
                       @Value("${queueforge.retry.max-delay:5m}") Duration maxDelay,
                       @Value("${queueforge.retry.max-attempts:5}") int defaultMaxAttempts,
                       @Value("${queueforge.retry.jitter-enabled:true}") boolean jitterEnabled,
                       @Value("${queueforge.retry.jitter-ratio:0.20}") double jitterRatio) {
        this.initialDelay = initialDelay;
        this.multiplier = Math.max(1.0, multiplier);
        this.maxDelay = maxDelay;
        this.defaultMaxAttempts = Math.max(1, Math.min(defaultMaxAttempts, 20));
        this.jitterEnabled = jitterEnabled;
        this.jitterRatio = Math.max(0.0, Math.min(jitterRatio, 0.9));
    }

    public Duration nextDelay(int attemptNumber) {
        int exponent = Math.max(0, attemptNumber - 1);
        double baseMillis = initialDelay.toMillis() * Math.pow(multiplier, Math.min(exponent, 30));
        long cappedMillis = Math.min(Math.round(baseMillis), maxDelay.toMillis());
        if (!jitterEnabled || jitterRatio == 0.0 || cappedMillis == 0) {
            return Duration.ofMillis(cappedMillis);
        }
        double lower = 1.0 - jitterRatio;
        double upper = 1.0 + jitterRatio;
        long jittered = Math.round(cappedMillis * ThreadLocalRandom.current().nextDouble(lower, upper));
        return Duration.ofMillis(Math.max(1, Math.min(jittered, maxDelay.toMillis())));
    }

    public int defaultMaxAttempts() {
        return defaultMaxAttempts;
    }
}
