package com.queueforge.api.worker;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.queueforge.api.handler.JobHandler;
import com.queueforge.api.handler.JobHandlerRegistry;
import com.queueforge.api.job.Job;
import com.queueforge.api.job.JobService;
import com.queueforge.api.job.JobAttempt;
import com.queueforge.api.retry.RetryService;
import com.queueforge.api.retry.PermanentJobException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class JobExecutionServiceTest {

    private final JobService jobService = mock(JobService.class);
    private final JobHandlerRegistry registry = mock(JobHandlerRegistry.class);
    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
    private final WorkerHealthService health = new WorkerHealthService(meterRegistry);
    private final RetryService retryService = mock(RetryService.class);
    private final JobExecutionService service = new JobExecutionService(jobService, registry, health, meterRegistry, retryService);

    @Test
    void claimsExecutesAndCompletesJob() throws Exception {
        UUID jobId = UUID.randomUUID();
        Job job = new Job(jobId, "SEND_EMAIL", new ObjectMapper().createObjectNode().put("to", "test@example.com"),
                0, 3, Instant.now());
        JobHandler handler = mock(JobHandler.class);
        JobAttempt attempt = new JobAttempt(UUID.randomUUID(), jobId, 1, "worker-a", job.getCreatedAt());
        when(jobService.claim(jobId, "worker-a")).thenReturn(Optional.of(new JobService.ClaimedJob(job, attempt)));
        when(registry.find("SEND_EMAIL")).thenReturn(handler);
        when(jobService.complete(any(JobService.ClaimedJob.class))).thenReturn(true);

        JobExecutionService.ExecutionResult result = service.execute(jobId, "worker-a");

        assertThat(result).isEqualTo(JobExecutionService.ExecutionResult.DURABLY_FINISHED);
        verify(jobService).claim(jobId, "worker-a");
        verify(handler).execute(job);
        verify(jobService).complete(any(JobService.ClaimedJob.class));
        verifyNoMoreInteractions(jobService);
    }

    @Test
    void duplicateDeliveryDoesNotExecuteWhenClaimWasLost() {
        UUID jobId = UUID.randomUUID();
        when(jobService.claim(jobId, "worker-b")).thenReturn(Optional.empty());

        JobExecutionService.ExecutionResult result = service.execute(jobId, "worker-b");

        assertThat(result).isEqualTo(JobExecutionService.ExecutionResult.SKIPPED);
        verify(jobService).claim(jobId, "worker-b");
        verifyNoMoreInteractions(jobService);
        verifyNoInteractions(registry);
    }

    @Test
    void unknownTypeIsPersistedAsFailure() {
        UUID jobId = UUID.randomUUID();
        Job job = new Job(jobId, "UNKNOWN", new ObjectMapper().createObjectNode(), 0, 3, Instant.now());
        JobAttempt attempt = new JobAttempt(UUID.randomUUID(), jobId, 1, "worker-c", job.getCreatedAt());
        when(jobService.claim(jobId, "worker-c")).thenReturn(Optional.of(new JobService.ClaimedJob(job, attempt)));
        when(registry.find("UNKNOWN")).thenReturn(null);
        when(retryService.handleFailure(any(JobService.ClaimedJob.class), any(PermanentJobException.class)))
                .thenReturn(new RetryService.FailureResult(true, true, null));

        JobExecutionService.ExecutionResult result = service.execute(jobId, "worker-c");

        assertThat(result).isEqualTo(JobExecutionService.ExecutionResult.DURABLY_FINISHED);
        verify(jobService).claim(jobId, "worker-c");
        verify(retryService).handleFailure(any(JobService.ClaimedJob.class), any(PermanentJobException.class));
        verifyNoMoreInteractions(jobService);
    }
}
