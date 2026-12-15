package com.queueforge.api.job;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface JobRepository extends JpaRepository<Job, UUID> {
    long countByStatus(JobStatus status);
    Page<Job> findAllByOrderByCreatedAtDesc(Pageable pageable);
    Page<Job> findByStatusOrderByCreatedAtDesc(JobStatus status, Pageable pageable);
    Page<Job> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);
    Page<Job> findByTenantIdAndStatusOrderByCreatedAtDesc(UUID tenantId, JobStatus status, Pageable pageable);
    java.util.Optional<Job> findByIdAndTenantId(UUID id, UUID tenantId);

    @Modifying
    @Query("""
            update Job j
               set j.status = com.queueforge.api.job.JobStatus.PROCESSING,
                   j.workerId = :workerId,
                   j.leaseToken = :leaseToken,
                   j.leaseExpiresAt = :leaseExpiresAt,
                   j.executionAttempts = j.executionAttempts + 1,
                   j.startedAt = :startedAt,
                   j.updatedAt = :startedAt,
                   j.lastError = null,
                   j.nextRetryAt = null
             where j.id = :jobId
               and j.status = com.queueforge.api.job.JobStatus.QUEUED
            """)
    int claimQueuedJob(@Param("jobId") UUID jobId, @Param("workerId") String workerId,
                       @Param("leaseToken") UUID leaseToken, @Param("startedAt") Instant startedAt,
                       @Param("leaseExpiresAt") Instant leaseExpiresAt);

    @Modifying
    @Query("""
            update Job j
               set j.status = com.queueforge.api.job.JobStatus.COMPLETED,
                   j.completedAt = :completedAt,
                   j.updatedAt = :completedAt,
                   j.nextRetryAt = null,
                   j.workerId = :workerId,
                   j.leaseToken = null,
                   j.leaseExpiresAt = null
             where j.id = :jobId
               and j.status = com.queueforge.api.job.JobStatus.PROCESSING
               and j.workerId = :workerId
               and j.leaseToken = :leaseToken
               and j.leaseExpiresAt > :completedAt
            """)
    int completeClaimedJob(@Param("jobId") UUID jobId, @Param("workerId") String workerId,
                           @Param("leaseToken") UUID leaseToken, @Param("completedAt") Instant completedAt);

    @Modifying
    @Query("""
            update Job j
               set j.status = com.queueforge.api.job.JobStatus.QUEUED,
                   j.workerId = null,
                   j.leaseToken = null,
                   j.leaseExpiresAt = null,
                   j.updatedAt = :recoveredAt,
                   j.lastError = :lastError
             where j.status = com.queueforge.api.job.JobStatus.PROCESSING
               and j.leaseExpiresAt <= :recoveredAt
            """)
    int requeueExpiredLeases(@Param("recoveredAt") Instant recoveredAt,
                             @Param("lastError") String lastError);

    @Modifying
    @Query("""
            update Job j
               set j.status = com.queueforge.api.job.JobStatus.RETRY_SCHEDULED,
                   j.nextRetryAt = :nextRetryAt,
                   j.lastError = :lastError,
                   j.updatedAt = :updatedAt,
                   j.workerId = null,
                   j.leaseToken = null,
                   j.leaseExpiresAt = null,
                   j.completedAt = null
             where j.id = :jobId
               and j.status = com.queueforge.api.job.JobStatus.PROCESSING
               and j.workerId = :workerId
               and j.leaseToken = :leaseToken
               and j.leaseExpiresAt > :updatedAt
            """)
    int scheduleRetry(@Param("jobId") UUID jobId, @Param("workerId") String workerId,
                      @Param("leaseToken") UUID leaseToken, @Param("nextRetryAt") Instant nextRetryAt,
                      @Param("lastError") String lastError, @Param("updatedAt") Instant updatedAt);

    @Modifying
    @Query("""
            update Job j
               set j.status = com.queueforge.api.job.JobStatus.DEAD,
                   j.nextRetryAt = null,
                   j.lastError = :lastError,
                   j.completedAt = :completedAt,
                   j.updatedAt = :completedAt,
                   j.workerId = :workerId,
                   j.leaseToken = null,
                   j.leaseExpiresAt = null
             where j.id = :jobId
               and j.status = com.queueforge.api.job.JobStatus.PROCESSING
               and j.workerId = :workerId
               and j.leaseToken = :leaseToken
               and j.leaseExpiresAt > :completedAt
            """)
    int markDead(@Param("jobId") UUID jobId, @Param("workerId") String workerId, @Param("leaseToken") UUID leaseToken,
                 @Param("lastError") String lastError, @Param("completedAt") Instant completedAt);

    @Modifying
    @Query("""
            update Job j
               set j.leaseExpiresAt = :leaseExpiresAt,
                   j.updatedAt = :now
             where j.id = :jobId
               and j.status = com.queueforge.api.job.JobStatus.PROCESSING
               and j.workerId = :workerId
               and j.leaseToken = :leaseToken
               and j.leaseExpiresAt > :now
            """)
    int renewLease(@Param("jobId") UUID jobId, @Param("workerId") String workerId,
                   @Param("leaseToken") UUID leaseToken, @Param("now") Instant now,
                   @Param("leaseExpiresAt") Instant leaseExpiresAt);

    @Query("select j.id from Job j where j.status = com.queueforge.api.job.JobStatus.RETRY_SCHEDULED and j.nextRetryAt <= :now order by j.nextRetryAt asc")
    java.util.List<UUID> findDueRetryJobIds(@Param("now") Instant now, Pageable pageable);

    @Modifying
    @Query("""
            update Job j
               set j.status = com.queueforge.api.job.JobStatus.QUEUED,
                   j.nextRetryAt = null,
                   j.updatedAt = :updatedAt
             where j.id = :jobId
               and j.status = com.queueforge.api.job.JobStatus.RETRY_SCHEDULED
               and j.nextRetryAt <= :updatedAt
            """)
    int releaseRetry(@Param("jobId") UUID jobId, @Param("updatedAt") Instant updatedAt);

    @Modifying
    @Query("""
            update Job j
               set j.status = com.queueforge.api.job.JobStatus.CANCELLED,
                   j.nextRetryAt = null,
                   j.updatedAt = :updatedAt
             where j.id = :jobId
               and j.tenantId = :tenantId
               and j.status in (com.queueforge.api.job.JobStatus.QUEUED, com.queueforge.api.job.JobStatus.RETRY_SCHEDULED)
            """)
    int cancelQueuedOrRetry(@Param("jobId") UUID jobId, @Param("tenantId") UUID tenantId,
                            @Param("updatedAt") Instant updatedAt);

    @Modifying
    @Query("""
            update Job j
               set j.status = com.queueforge.api.job.JobStatus.QUEUED,
                   j.nextRetryAt = null,
                   j.workerId = null,
                   j.leaseToken = null,
                   j.leaseExpiresAt = null,
                   j.lastError = null,
                   j.completedAt = null,
                   j.updatedAt = :updatedAt
             where j.id = :jobId
               and j.tenantId = :tenantId
               and j.status = com.queueforge.api.job.JobStatus.DEAD
            """)
    int replayDead(@Param("jobId") UUID jobId, @Param("tenantId") UUID tenantId,
                   @Param("updatedAt") Instant updatedAt);
}
