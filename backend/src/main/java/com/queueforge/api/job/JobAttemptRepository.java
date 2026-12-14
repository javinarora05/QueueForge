package com.queueforge.api.job;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface JobAttemptRepository extends JpaRepository<JobAttempt, UUID> {
    List<JobAttempt> findByJobId(UUID jobId, Sort sort);

    @Modifying
    @Query("""
            update JobAttempt a
               set a.finishedAt = :finishedAt,
                   a.durationMs = :durationMs,
                   a.outcome = com.queueforge.api.job.JobAttempt.Outcome.SUCCEEDED,
                   a.retryable = false
             where a.id = :attemptId
            """)
    int markSucceeded(@Param("attemptId") UUID attemptId, @Param("finishedAt") Instant finishedAt,
                      @Param("durationMs") long durationMs);

    @Modifying
    @Query("""
            update JobAttempt a
               set a.finishedAt = :finishedAt,
                   a.durationMs = :durationMs,
                   a.outcome = com.queueforge.api.job.JobAttempt.Outcome.FAILED,
                   a.errorType = :errorType,
                   a.errorMessage = :errorMessage,
                   a.retryable = :retryable
             where a.id = :attemptId
            """)
    int markFailed(@Param("attemptId") UUID attemptId, @Param("finishedAt") Instant finishedAt,
                   @Param("durationMs") long durationMs, @Param("errorType") String errorType,
                   @Param("errorMessage") String errorMessage, @Param("retryable") boolean retryable);
}
