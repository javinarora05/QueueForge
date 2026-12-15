package com.queueforge.api.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecretConfigurationValidatorTest {
    @Test
    void productionRejectsPlaceholderSecrets() {
        SecretConfigurationValidator validator = new SecretConfigurationValidator(
                "production", "queueforge", "change-me-in-production");

        assertThatThrownBy(validator::validateForTest)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SPRING_DATASOURCE_PASSWORD");
    }

    @Test
    void productionAcceptsStrongConfiguredSecrets() {
        SecretConfigurationValidator validator = new SecretConfigurationValidator(
                "production", "a-strong-local-password-123", "a-strong-webhook-encryption-key-123456");

        assertThatCode(validator::validateForTest).doesNotThrowAnyException();
    }

    @Test
    void localDevelopmentMayUseDocumentedLocalDefaults() {
        SecretConfigurationValidator validator = new SecretConfigurationValidator(
                "local", "queueforge", "local-development-webhook-key-change-before-sharing");

        assertThatCode(validator::validateForTest).doesNotThrowAnyException();
    }
}
