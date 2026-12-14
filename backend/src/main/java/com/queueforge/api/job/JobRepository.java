package com.queueforge.api.job;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface JobRepository extends JpaRepository<Job, UUID> {
    Page<Job> findAllByOrderByCreatedAtDesc(Pageable pageable);
    Page<Job> findByStatusOrderByCreatedAtDesc(JobStatus status, Pageable pageable);

    @Modifying
    @Query("""
            update Job j
               set j.status = com.queueforge.api.job.JobStatus.PROCESSING,
                   j.workerId = :workerId,
                   j.executionAttempts = j.executionAttempts + 1,
                   j.startedAt = :startedAt,
                   j.updatedAt = :startedAt,
                   j.lastError = null,
                   j.nextRetryAt = null
             where j.id = :jobId
               and j.status = com.queueforge.api.job.JobStatus.QUEUED
            """)
    int claimQueuedJob(@Param("jobId") UUID jobId, @Param("workerId") String workerId,
                       @Param("startedAt") java.time.Instant startedAt);

    @Modifying
    @Query("""
            update Job j
               set j.status = com.queueforge.api.job.JobStatus.COMPLETED,
                   j.completedAt = :completedAt,
                   j.updatedAt = :completedAt,
                   j.nextRetryAt = null,
                   j.workerId = :workerId
             where j.id = :jobId
               and j.status = com.queueforge.api.job.JobStatus.PROCESSING
               and j.workerId = :workerId
            """)
    int completeClaimedJob(@Param("jobId") UUID jobId, @Param("workerId") String workerId,
                           @Param("completedAt") java.time.Instant completedAt);

    @Modifying
    @Query("""
            update Job j
               set j.status = com.queueforge.api.job.JobStatus.FAILED,
                   j.lastError = :lastError,
                   j.completedAt = :failedAt,
                   j.updatedAt = :failedAt,
                   j.workerId = :workerId
             where j.id = :jobId
               and j.status = com.queueforge.api.job.JobStatus.PROCESSING
               and j.workerId = :workerId
            """)
    int failClaimedJob(@Param("jobId") UUID jobId, @Param("workerId") String workerId,
                       @Param("lastError") String lastError, @Param("failedAt") java.time.Instant failedAt);

    @Modifying
    @Query("""
            update Job j
               set j.status = com.queueforge.api.job.JobStatus.QUEUED,
                   j.workerId = null,
                   j.updatedAt = :recoveredAt,
                   j.lastError = :lastError
             where j.status = com.queueforge.api.job.JobStatus.PROCESSING
               and j.startedAt < :staleBefore
            """)
    int requeueStaleJobs(@Param("staleBefore") java.time.Instant staleBefore,
                         @Param("recoveredAt") java.time.Instant recoveredAt,
                         @Param("lastError") String lastError);

    @Modifying
    @Query("""
            update Job j
               set j.status = com.queueforge.api.job.JobStatus.RETRY_SCHEDULED,
                   j.nextRetryAt = :nextRetryAt,
                   j.lastError = :lastError,
                   j.updatedAt = :updatedAt,
                   j.workerId = null,
                   j.completedAt = null
             where j.id = :jobId
               and j.status = com.queueforge.api.job.JobStatus.PROCESSING
               and j.workerId = :workerId
            """)
    int scheduleRetry(@Param("jobId") UUID jobId, @Param("workerId") String workerId,
                      @Param("nextRetryAt") java.time.Instant nextRetryAt,
                      @Param("lastError") String lastError, @Param("updatedAt") java.time.Instant updatedAt);

    @Modifying
    @Query("""
            update Job j
               set j.status = com.queueforge.api.job.JobStatus.DEAD,
                   j.nextRetryAt = null,
                   j.lastError = :lastError,
                   j.completedAt = :completedAt,
                   j.updatedAt = :completedAt,
                   j.workerId = :workerId
             where j.id = :jobId
               and j.status = com.queueforge.api.job.JobStatus.PROCESSING
               and j.workerId = :workerId
            """)
    int markDead(@Param("jobId") UUID jobId, @Param("workerId") String workerId,
                 @Param("lastError") String lastError, @Param("completedAt") java.time.Instant completedAt);

    @Query("select j.id from Job j where j.status = com.queueforge.api.job.JobStatus.RETRY_SCHEDULED and j.nextRetryAt <= :now order by j.nextRetryAt asc")
    java.util.List<UUID> findDueRetryJobIds(@Param("now") java.time.Instant now, Pageable pageable);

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
    int releaseRetry(@Param("jobId") UUID jobId, @Param("updatedAt") java.time.Instant updatedAt);

    @Modifying
    @Query("""
            update Job j
               set j.status = com.queueforge.api.job.JobStatus.CANCELLED,
                   j.nextRetryAt = null,
                   j.updatedAt = :updatedAt
             where j.id = :jobId
               and j.status in (com.queueforge.api.job.JobStatus.QUEUED, com.queueforge.api.job.JobStatus.RETRY_SCHEDULED)
            """)
    int cancelQueuedOrRetry(@Param("jobId") UUID jobId, @Param("updatedAt") java.time.Instant updatedAt);
}
