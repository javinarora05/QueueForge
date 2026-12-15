package com.queueforge.api.apikey;

import java.time.Instant;
import java.util.UUID;

public record ApiKeyResponse(UUID id, String name, String keyPrefix, ApiKey.Status status,
                             Instant createdAt, Instant lastUsedAt, Instant expiresAt,
                             Instant revokedAt, String rawKey) {
    public static ApiKeyResponse safe(ApiKey key) {
        return new ApiKeyResponse(key.getId(), key.getName(), key.getKeyPrefix(), key.getStatus(),
                key.getCreatedAt(), key.getLastUsedAt(), key.getExpiresAt(), key.getRevokedAt(), null);
    }

    public static ApiKeyResponse created(ApiKey key, String rawKey) {
        return new ApiKeyResponse(key.getId(), key.getName(), key.getKeyPrefix(), key.getStatus(),
                key.getCreatedAt(), key.getLastUsedAt(), key.getExpiresAt(), key.getRevokedAt(), rawKey);
    }
}
