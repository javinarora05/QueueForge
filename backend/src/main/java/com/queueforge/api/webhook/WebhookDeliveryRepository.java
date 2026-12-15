package com.queueforge.api.webhook;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WebhookDeliveryRepository extends JpaRepository<WebhookDelivery, UUID> {
    long countByStatus(WebhookDelivery.Status status);
    List<WebhookDelivery> findByEndpointIdOrderByCreatedAtDesc(UUID endpointId, Pageable pageable);
    Optional<WebhookDelivery> findByIdAndTenantId(UUID id, UUID tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from WebhookDelivery d where d.id = :id and d.tenantId = :tenantId")
    Optional<WebhookDelivery> findForUpdateByIdAndTenantId(@Param("id") UUID id, @Param("tenantId") UUID tenantId);

    @Query("select d.id from WebhookDelivery d where d.status in (com.queueforge.api.webhook.WebhookDelivery.Status.PENDING, com.queueforge.api.webhook.WebhookDelivery.Status.RETRY_SCHEDULED) and d.nextAttemptAt <= :now order by d.nextAttemptAt asc")
    List<UUID> findDueIds(@Param("now") Instant now, Pageable pageable);

    @Modifying
    @Query("update WebhookDelivery d set d.status = com.queueforge.api.webhook.WebhookDelivery.Status.PROCESSING, d.workerId = :workerId, d.processingStartedAt = :now, d.attemptCount = d.attemptCount + 1 where d.id = :id and d.status in (com.queueforge.api.webhook.WebhookDelivery.Status.PENDING, com.queueforge.api.webhook.WebhookDelivery.Status.RETRY_SCHEDULED) and d.nextAttemptAt <= :now")
    int claim(@Param("id") UUID id, @Param("workerId") String workerId, @Param("now") Instant now);

    @Modifying
    @Query("update WebhookDelivery d set d.status = com.queueforge.api.webhook.WebhookDelivery.Status.RETRY_SCHEDULED, d.nextAttemptAt = :nextAt, d.lastError = :error, d.workerId = null, d.processingStartedAt = null where d.id = :id and d.status = com.queueforge.api.webhook.WebhookDelivery.Status.PROCESSING and d.workerId = :workerId")
    int scheduleRetry(@Param("id") UUID id, @Param("workerId") String workerId, @Param("nextAt") Instant nextAt, @Param("error") String error);

    @Modifying
    @Query("update WebhookDelivery d set d.status = com.queueforge.api.webhook.WebhookDelivery.Status.SUCCEEDED, d.completedAt = :finishedAt, d.lastResponseStatus = :responseStatus, d.lastError = null, d.workerId = null, d.processingStartedAt = null where d.id = :id and d.status = com.queueforge.api.webhook.WebhookDelivery.Status.PROCESSING and d.workerId = :workerId")
    int markSucceeded(@Param("id") UUID id, @Param("workerId") String workerId, @Param("finishedAt") Instant finishedAt, @Param("responseStatus") int responseStatus);

    @Modifying
    @Query("update WebhookDelivery d set d.status = com.queueforge.api.webhook.WebhookDelivery.Status.FAILED, d.completedAt = :finishedAt, d.lastResponseStatus = :responseStatus, d.lastError = :error, d.workerId = null, d.processingStartedAt = null where d.id = :id and d.status = com.queueforge.api.webhook.WebhookDelivery.Status.PROCESSING and d.workerId = :workerId")
    int markFailed(@Param("id") UUID id, @Param("workerId") String workerId, @Param("finishedAt") Instant finishedAt, @Param("responseStatus") Integer responseStatus, @Param("error") String error);

    @Modifying
    @Query("update WebhookDelivery d set d.status = com.queueforge.api.webhook.WebhookDelivery.Status.RETRY_SCHEDULED, d.nextAttemptAt = :now, d.workerId = null, d.processingStartedAt = null, d.lastError = :error where d.status = com.queueforge.api.webhook.WebhookDelivery.Status.PROCESSING and d.processingStartedAt < :staleBefore and d.attemptCount < d.maxAttempts")
    int recoverStaleForRetry(@Param("staleBefore") Instant staleBefore, @Param("now") Instant now, @Param("error") String error);

    @Modifying
    @Query("update WebhookDelivery d set d.status = com.queueforge.api.webhook.WebhookDelivery.Status.FAILED, d.completedAt = :now, d.workerId = null, d.processingStartedAt = null, d.lastError = :error where d.status = com.queueforge.api.webhook.WebhookDelivery.Status.PROCESSING and d.processingStartedAt < :staleBefore and d.attemptCount >= d.maxAttempts")
    int recoverStaleExhausted(@Param("staleBefore") Instant staleBefore, @Param("now") Instant now, @Param("error") String error);
}
