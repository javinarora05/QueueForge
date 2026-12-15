package com.queueforge.api.retry;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.queueforge.api.job.Job;
import com.queueforge.api.job.JobAttempt;
import com.queueforge.api.job.JobAttemptRepository;
import com.queueforge.api.job.JobRepository;
import com.queueforge.api.job.JobService;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RetryServiceTest {
    private final JobRepository jobRepository = mock(JobRepository.class);
    private final JobAttemptRepository attemptRepository = mock(JobAttemptRepository.class);
    private final RetryPolicy policy = new RetryPolicy(Duration.ofSeconds(2), 2.0, Duration.ofMinutes(5), 5, false, 0.2);
    private final RetryService service = new RetryService(jobRepository, attemptRepository, policy);

    @Test
    void transientFailureSchedulesRetryWithoutPrematurePublication() {
        UUID jobId = UUID.randomUUID();
        Job job = new Job(jobId, "SEND_EMAIL", new ObjectMapper().createObjectNode().put("to", "a@b.com"), 0, 3, Instant.now());
        JobAttempt attempt = new JobAttempt(UUID.randomUUID(), jobId, 1, "worker-1", Instant.now());
        when(attemptRepository.markFailed(any(), any(), anyLong(), any(), any(), eq(true))).thenReturn(1);
        when(jobRepository.scheduleRetry(eq(jobId), eq("worker-1"), any(UUID.class), any(), any(), any())).thenReturn(1);
        when(attemptRepository.markFailed(any(), any(), anyLong(), any(), any(), eq(true))).thenReturn(1);

        RetryService.FailureResult result = service.handleFailure(new JobService.ClaimedJob(job, attempt),
                new RetryableJobException("temporary"));

        assertThat(result.dead()).isFalse();
        assertThat(result.nextRetryAt()).isNotNull();
        verify(jobRepository, never()).markDead(any(), any(), any(), any(), any());
    }

    @Test
    void exhaustedFailureMovesJobToDeadLetterQueue() {
        UUID jobId = UUID.randomUUID();
        Job job = new Job(jobId, "SEND_EMAIL", new ObjectMapper().createObjectNode().put("to", "a@b.com"), 0, 3, Instant.now());
        JobAttempt attempt = new JobAttempt(UUID.randomUUID(), jobId, 3, "worker-1", Instant.now());
        when(attemptRepository.markFailed(any(), any(), anyLong(), any(), any(), eq(true))).thenReturn(1);
        when(jobRepository.markDead(eq(jobId), eq("worker-1"), any(UUID.class), any(), any())).thenReturn(1);
        when(attemptRepository.markFailed(any(), any(), anyLong(), any(), any(), eq(true))).thenReturn(1);

        RetryService.FailureResult result = service.handleFailure(new JobService.ClaimedJob(job, attempt),
                new RetryableJobException("temporary"));

        assertThat(result.dead()).isTrue();
        verify(jobRepository).markDead(eq(jobId), eq("worker-1"), any(UUID.class), any(), any());
    }
}
