package com.queueforge.api.webhook;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebhookSecurityTest {
    private final SsrfProtection protection = new SsrfProtection();

    @Test
    void blocksLoopbackWebhookTargets() {
        assertThatThrownBy(() -> protection.validate("http://127.0.0.1:8080/callback"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("private or local");
    }

    @Test
    void blocksPrivateWebhookTargets() {
        assertThatThrownBy(() -> protection.validate("http://192.168.1.10/callback"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("private or local");
    }

    @Test
    void blocksMetadataAndReservedTargets() {
        assertThatThrownBy(() -> protection.validate("http://169.254.169.254/latest/meta-data"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("private or local");
        assertThatThrownBy(() -> protection.validate("http://198.18.0.1/callback"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("private or local");
    }

    @Test
    void blocksIpv4MappedLoopbackTargets() {
        assertThatThrownBy(() -> protection.validate("http://[::ffff:127.0.0.1]:8080/callback"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("private or local");
    }
}
