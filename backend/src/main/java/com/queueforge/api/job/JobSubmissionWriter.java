package com.queueforge.api.job;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.queueforge.api.idempotency.IdempotencyKey;
import com.queueforge.api.idempotency.IdempotencyKeyRepository;
import com.queueforge.api.outbox.OutboxEvent;
import com.queueforge.api.outbox.OutboxEventRepository;
import com.queueforge.api.retry.RetryPolicy;
import com.queueforge.api.metrics.RelayMetrics;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class JobSubmissionWriter {
    private final JobRepository jobRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final IdempotencyKeyRepository idempotencyKeyRepository;
    private final ObjectMapper objectMapper;
    private final RetryPolicy retryPolicy;
    private final RelayMetrics metrics;

    public JobSubmissionWriter(JobRepository jobRepository, OutboxEventRepository outboxEventRepository,
                               IdempotencyKeyRepository idempotencyKeyRepository, ObjectMapper objectMapper,
                               RetryPolicy retryPolicy, RelayMetrics metrics) {
        this.jobRepository = jobRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.idempotencyKeyRepository = idempotencyKeyRepository;
        this.objectMapper = objectMapper;
        this.retryPolicy = retryPolicy;
        this.metrics = metrics;
    }

    @Transactional
    public JobResponse write(CreateJobRequest request, UUID tenantId, String idempotencyKey, String requestHash) {
        UUID jobId = UUID.randomUUID();
        Instant scheduledAt = request.effectiveScheduledAt();
        Job job = new Job(jobId, tenantId, request.type(), request.payload(), request.effectivePriority(),
                request.effectiveMaxAttempts(retryPolicy.defaultMaxAttempts()), scheduledAt);
        jobRepository.save(job);
        outboxEventRepository.save(new OutboxEvent(UUID.randomUUID(), jobId, "JOB_SUBMITTED", serialize(job)));
        if (idempotencyKey != null) {
            idempotencyKeyRepository.save(new IdempotencyKey(UUID.randomUUID(), tenantId, idempotencyKey, requestHash, jobId));
        }
        metrics.jobSubmitted();
        return JobResponse.from(job);
    }

    private String serialize(Job job) {
        try {
            return objectMapper.writeValueAsString(new JobEventPayload(job.getId(), job.getType(), job.getPayload(),
                    job.getPriority(), job.getMaxAttempts(), job.getScheduledAt()));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize job outbox event", exception);
        }
    }
}
