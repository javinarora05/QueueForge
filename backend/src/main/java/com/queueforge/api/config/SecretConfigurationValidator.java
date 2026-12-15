package com.queueforge.api.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.util.Set;

@Component
public class SecretConfigurationValidator {
    private static final Set<String> INSECURE_PASSWORDS = Set.of("", "queueforge", "change-me-locally", "password", "change-me");
    private static final Set<String> INSECURE_KEYS = Set.of("", "change-me-in-production", "replace-with-a-long-random-secret");

    private final String environment;
    private final String databasePassword;
    private final String webhookEncryptionKey;

    public SecretConfigurationValidator(
            @Value("${queueforge.environment:local}") String environment,
            @Value("${spring.datasource.password:}") String databasePassword,
            @Value("${queueforge.webhook.encryption-key:}") String webhookEncryptionKey) {
        this.environment = environment;
        this.databasePassword = databasePassword;
        this.webhookEncryptionKey = webhookEncryptionKey;
    }

    @PostConstruct
    public void validateAtStartup() {
        if (!"production".equalsIgnoreCase(environment)) return;
        if (INSECURE_PASSWORDS.contains(databasePassword) || databasePassword.length() < 16) {
            throw new IllegalStateException("Production startup requires SPRING_DATASOURCE_PASSWORD with at least 16 characters");
        }
        if (INSECURE_KEYS.contains(webhookEncryptionKey)
                || webhookEncryptionKey.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("Production startup requires QUEUEFORGE_WEBHOOK_ENCRYPTION_KEY with at least 32 bytes");
        }
    }

    public void validateForTest() {
        validateAtStartup();
    }
}

