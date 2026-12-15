package com.queueforge.api.apikey;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApiKeyRepository extends JpaRepository<ApiKey, UUID> {
    Optional<ApiKey> findByKeyHash(String keyHash);
    List<ApiKey> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    long countByStatus(ApiKey.Status status);

    @Modifying
    @Query("update ApiKey k set k.lastUsedAt = :lastUsedAt where k.id = :keyId")
    int touchLastUsed(@Param("keyId") UUID keyId, @Param("lastUsedAt") Instant lastUsedAt);

    @Modifying
    @Query("update ApiKey k set k.status = com.queueforge.api.apikey.ApiKey.Status.REVOKED, k.revokedAt = :revokedAt where k.id = :keyId and k.tenantId = :tenantId and k.status = com.queueforge.api.apikey.ApiKey.Status.ACTIVE")
    int revoke(@Param("keyId") UUID keyId, @Param("tenantId") UUID tenantId, @Param("revokedAt") Instant revokedAt);
}
