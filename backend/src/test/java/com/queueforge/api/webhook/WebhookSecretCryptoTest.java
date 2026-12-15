package com.queueforge.api.webhook;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WebhookSecretCryptoTest {
    @Test
    void encryptsAndDecryptsWithoutReturningPlaintextCiphertext() {
        WebhookSecretCrypto crypto = new WebhookSecretCrypto("test-encryption-key");
        String encrypted = crypto.encrypt("webhook-secret");

        assertThat(encrypted).doesNotContain("webhook-secret");
        assertThat(crypto.decrypt(encrypted)).isEqualTo("webhook-secret");
    }
}
