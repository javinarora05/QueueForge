package com.queueforge.api.webhook;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface WebhookReplayAuditRepository extends JpaRepository<WebhookReplayAudit, UUID> {
}
