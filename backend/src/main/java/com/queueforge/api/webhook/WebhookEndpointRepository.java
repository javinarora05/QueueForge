package com.queueforge.api.webhook;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WebhookEndpointRepository extends JpaRepository<WebhookEndpoint, UUID> {
    List<WebhookEndpoint> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    Optional<WebhookEndpoint> findByIdAndTenantId(UUID id, UUID tenantId);
    List<WebhookEndpoint> findByTenantIdAndStatus(UUID tenantId, WebhookEndpoint.Status status);
}
