package com.queueforge.api.retry;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class RetryPolicyTest {
    @Test
    void exponentialDelayIsCappedWithoutJitter() {
        RetryPolicy policy = new RetryPolicy(Duration.ofSeconds(2), 2.0, Duration.ofSeconds(5), 5, false, 0.2);

        assertThat(policy.nextDelay(1)).isEqualTo(Duration.ofSeconds(2));
        assertThat(policy.nextDelay(2)).isEqualTo(Duration.ofSeconds(4));
        assertThat(policy.nextDelay(3)).isEqualTo(Duration.ofSeconds(5));
    }

    @Test
    void jitterStaysWithinConfiguredBounds() {
        RetryPolicy policy = new RetryPolicy(Duration.ofSeconds(10), 2.0, Duration.ofMinutes(5), 5, true, 0.2);

        for (int index = 0; index < 100; index++) {
            Duration delay = policy.nextDelay(1);
            assertThat(delay).isBetween(Duration.ofSeconds(8), Duration.ofSeconds(12));
        }
    }
}
