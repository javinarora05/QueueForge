package com.queueforge.api.worker;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.queueforge.api.handler.JobHandler;
import com.queueforge.api.handler.JobHandlerRegistry;
import com.queueforge.api.job.Job;
import com.queueforge.api.job.JobAttempt;
import com.queueforge.api.job.JobService;
import com.queueforge.api.retry.RetryService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class JobExecutionServiceLeaseTest {
    private final JobService jobService = mock(JobService.class);
    private final JobHandlerRegistry registry = mock(JobHandlerRegistry.class);
    private final WorkerHealthService health = new WorkerHealthService(new SimpleMeterRegistry());
    private final RetryService retryService = mock(RetryService.class);
    private final ScheduledExecutorService scheduler = mock(ScheduledExecutorService.class);
    private final ScheduledFuture<?> future = mock(ScheduledFuture.class);
    private final JobExecutionService service = new JobExecutionService(jobService, registry, health,
            new SimpleMeterRegistry(), retryService, scheduler, Duration.ofMillis(300));

    @Test
    void renewsLeaseWhileHandlerRuns() throws Exception {
        UUID id = UUID.randomUUID();
        Job job = new Job(id, "SEND_EMAIL", new ObjectMapper().createObjectNode().put("to", "a@b.com"), 0, 3, Instant.now());
        JobAttempt attempt = new JobAttempt(UUID.randomUUID(), id, 1, "worker-a", Instant.now());
        JobService.ClaimedJob claimed = new JobService.ClaimedJob(job, attempt);
        JobHandler handler = mock(JobHandler.class);
        var renewal = org.mockito.ArgumentCaptor.forClass(Runnable.class);
        when(jobService.claim(id, "worker-a")).thenReturn(Optional.of(claimed));
        when(registry.find("SEND_EMAIL")).thenReturn(handler);
        when(jobService.complete(claimed)).thenReturn(true);
        when(jobService.renewLease(eq(claimed), any())).thenReturn(true);
        doReturn(future).when(scheduler).scheduleAtFixedRate(renewal.capture(), anyLong(), anyLong(), any());
        doAnswer(invocation -> {
            renewal.getValue().run();
            return null;
        }).when(handler).execute(job);

        assertThat(service.execute(id, "worker-a")).isEqualTo(JobExecutionService.ExecutionResult.DURABLY_FINISHED);
        verify(jobService).renewLease(eq(claimed), any());
        verify(jobService).complete(claimed);
        verify(future).cancel(false);
    }

    @Test
    void lostLeasePreventsFinalization() throws Exception {
        UUID id = UUID.randomUUID();
        Job job = new Job(id, "SEND_EMAIL", new ObjectMapper().createObjectNode().put("to", "a@b.com"), 0, 3, Instant.now());
        JobAttempt attempt = new JobAttempt(UUID.randomUUID(), id, 1, "worker-b", Instant.now());
        JobService.ClaimedJob claimed = new JobService.ClaimedJob(job, attempt);
        JobHandler handler = mock(JobHandler.class);
        var renewal = org.mockito.ArgumentCaptor.forClass(Runnable.class);
        when(jobService.claim(id, "worker-b")).thenReturn(Optional.of(claimed));
        when(registry.find("SEND_EMAIL")).thenReturn(handler);
        when(jobService.renewLease(eq(claimed), any())).thenReturn(false);
        doReturn(future).when(scheduler).scheduleAtFixedRate(renewal.capture(), anyLong(), anyLong(), any());
        doAnswer(invocation -> {
            renewal.getValue().run();
            return null;
        }).when(handler).execute(job);

        assertThat(service.execute(id, "worker-b")).isEqualTo(JobExecutionService.ExecutionResult.NOT_DURABLE);
        verify(jobService, never()).complete(any());
        verify(future).cancel(false);
    }
}

