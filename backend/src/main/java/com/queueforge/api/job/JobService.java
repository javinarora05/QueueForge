package com.queueforge.api.job;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.queueforge.api.outbox.OutboxEvent;
import com.queueforge.api.outbox.OutboxEventRepository;
import com.queueforge.api.retry.RetryPolicy;
import com.queueforge.api.webhook.WebhookService;
import com.queueforge.api.metrics.RelayMetrics;
import com.queueforge.api.idempotency.IdempotencyConflictException;
import com.queueforge.api.idempotency.IdempotencyKey;
import com.queueforge.api.idempotency.IdempotencyKeyRepository;
import com.queueforge.api.idempotency.RequestHashService;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.UUID;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Service
public class JobService {

    private final JobRepository jobRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final JobAttemptRepository attemptRepository;
    private final ObjectMapper objectMapper;
    private final RetryPolicy retryPolicy;
    private final JobSubmissionWriter submissionWriter;
    private final IdempotencyKeyRepository idempotencyKeyRepository;
    private final RequestHashService requestHashService;
    private final WebhookService webhookService;
    private final RelayMetrics metrics;
    private final Duration leaseDuration;

    public JobService(JobRepository jobRepository, OutboxEventRepository outboxEventRepository,
                      JobAttemptRepository attemptRepository, ObjectMapper objectMapper,
                      RetryPolicy retryPolicy, JobSubmissionWriter submissionWriter,
                      IdempotencyKeyRepository idempotencyKeyRepository, RequestHashService requestHashService,
                      WebhookService webhookService, RelayMetrics metrics,
                      @Value("${queueforge.worker.claim-idle-time:30s}") Duration leaseDuration) {
        this.jobRepository = jobRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.attemptRepository = attemptRepository;
        this.objectMapper = objectMapper;
        this.retryPolicy = retryPolicy;
        this.submissionWriter = submissionWriter;
        this.idempotencyKeyRepository = idempotencyKeyRepository;
        this.requestHashService = requestHashService;
        this.webhookService = webhookService;
        this.metrics = metrics;
        this.leaseDuration = leaseDuration;
    }

    public SubmissionResult submit(CreateJobRequest request, UUID tenantId, String suppliedKey) {
        String idempotencyKey = normalizeKey(suppliedKey);
        String requestHash = idempotencyKey == null ? null : requestHashService.hash(request, retryPolicy.defaultMaxAttempts());
        if (idempotencyKey != null) {
            java.util.Optional<IdempotencyKey> existing = idempotencyKeyRepository.findByTenantIdAndKeyValue(tenantId, idempotencyKey);
            if (existing.isPresent()) {
                return resolveExisting(existing.get(), requestHash);
            }
        }
        try {
            return new SubmissionResult(submissionWriter.write(request, tenantId, idempotencyKey, requestHash), false);
        } catch (DataIntegrityViolationException exception) {
            if (idempotencyKey == null) {
                throw exception;
            }
            IdempotencyKey existing = idempotencyKeyRepository.findByTenantIdAndKeyValue(tenantId, idempotencyKey)
                    .orElseThrow(() -> exception);
            return resolveExisting(existing, requestHash);
        }
    }

    @Transactional(readOnly = true)
    public Page<JobResponse> findAll(UUID tenantId, Pageable pageable) {
        return jobRepository.findByTenantIdOrderByCreatedAtDesc(tenantId, pageable).map(JobResponse::from);
    }

    @Transactional(readOnly = true)
    public JobResponse findById(UUID tenantId, UUID id) {
        return jobRepository.findByIdAndTenantId(id, tenantId).map(JobResponse::from)
                .orElseThrow(() -> new EntityNotFoundException("Job not found: " + id));
    }

    @Transactional
    public Optional<ClaimedJob> claim(UUID jobId, String workerId) {
        Instant startedAt = Instant.now();
        UUID leaseToken = UUID.randomUUID();
        Instant leaseExpiresAt = startedAt.plus(leaseDuration);
        if (jobRepository.claimQueuedJob(jobId, workerId, leaseToken, startedAt, leaseExpiresAt) != 1) {
            return Optional.empty();
        }
        Job job = jobRepository.findById(jobId).orElseThrow();
        metrics.jobQueueWait().record(Duration.between(job.getCreatedAt(), startedAt));
        JobAttempt attempt = attemptRepository.save(new JobAttempt(UUID.randomUUID(), jobId,
                job.getExecutionAttempts(), workerId, startedAt));
        return Optional.of(new ClaimedJob(job, attempt, leaseToken, leaseExpiresAt));
    }

    @Transactional
    public boolean complete(ClaimedJob claimedJob) {
        Instant finishedAt = Instant.now();
        if (jobRepository.completeClaimedJob(claimedJob.job().getId(), claimedJob.attempt().getWorkerId(), claimedJob.leaseToken(), finishedAt) != 1) {
            return false;
        }
        if (attemptRepository.markSucceeded(claimedJob.attempt().getId(), finishedAt,
                Duration.between(claimedJob.attempt().getStartedAt(), finishedAt).toMillis()) != 1) {
            throw new IllegalStateException("Unable to persist successful job attempt " + claimedJob.attempt().getId());
        }
        if (claimedJob.job().getTenantId() != null) {
            webhookService.enqueueJobEvent(claimedJob.job(), "job.completed");
        }
        metrics.jobCompleted();
        return true;
    }

    @Transactional(readOnly = true)
    public Page<JobResponse> findDead(UUID tenantId, Pageable pageable) {
        return jobRepository.findByTenantIdAndStatusOrderByCreatedAtDesc(tenantId, JobStatus.DEAD, pageable).map(JobResponse::from);
    }

    @Transactional(readOnly = true)
    public java.util.List<JobAttempt> findAttempts(UUID tenantId, UUID jobId) {
        if (jobRepository.findByIdAndTenantId(jobId, tenantId).isEmpty()) {
            throw new EntityNotFoundException("Job not found: " + jobId);
        }
        return attemptRepository.findByJobId(jobId, Sort.by(Sort.Direction.ASC, "attemptNumber"));
    }

    @Transactional
    public boolean cancel(UUID tenantId, UUID jobId) {
        return jobRepository.findByIdAndTenantId(jobId, tenantId).map(job ->
                jobRepository.cancelQueuedOrRetry(jobId, tenantId, Instant.now()) == 1).orElse(false);
    }

    @Transactional
    public boolean replayDead(UUID tenantId, UUID jobId) {
        if (jobRepository.replayDead(jobId, tenantId, Instant.now()) != 1) {
            return false;
        }
        Job job = jobRepository.findByIdAndTenantId(jobId, tenantId).orElseThrow();
        outboxEventRepository.save(new OutboxEvent(UUID.randomUUID(), jobId, "JOB_REPLAYED", serialize(job)));
        return true;
    }

    @Transactional
    public int releaseDueRetries() {
        Instant now = Instant.now();
        int released = 0;
        for (UUID jobId : jobRepository.findDueRetryJobIds(now, PageRequest.of(0, 100))) {
            if (jobRepository.releaseRetry(jobId, now) == 1) {
                Job job = jobRepository.findById(jobId).orElseThrow();
                outboxEventRepository.save(new OutboxEvent(UUID.randomUUID(), jobId, "JOB_RETRY_READY", serialize(job)));
                released++;
            }
        }
        return released;
    }

    @Transactional
    public int requeueExpiredLeases() {
        Instant now = Instant.now();
        return jobRepository.requeueExpiredLeases(now,
                "Worker lease expired; job returned to the queue");
    }

    @Transactional
    public boolean renewLease(ClaimedJob claimedJob, Instant now) {
        Instant nextExpiry = now.plus(leaseDuration);
        return jobRepository.renewLease(claimedJob.job().getId(), claimedJob.attempt().getWorkerId(),
                claimedJob.leaseToken(), now, nextExpiry) == 1;
    }

    private String serialize(Job job) {
        try {
            return objectMapper.writeValueAsString(new JobEventPayload(job.getId(), job.getType(), job.getPayload(), job.getPriority(), job.getMaxAttempts(), job.getScheduledAt()));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize job outbox event", exception);
        }
    }

    private SubmissionResult resolveExisting(IdempotencyKey existing, String requestHash) {
        if (!existing.getRequestHash().equals(requestHash)) {
            throw new IdempotencyConflictException("Idempotency-Key was already used with a different request");
        }
        Job job = jobRepository.findById(existing.getJobId()).orElseThrow();
        return new SubmissionResult(JobResponse.from(job), true);
    }

    private String normalizeKey(String suppliedKey) {
        if (suppliedKey == null || suppliedKey.isBlank()) {
            return null;
        }
        String key = suppliedKey.trim();
        if (key.length() > 200) {
            throw new IllegalArgumentException("Idempotency-Key must be at most 200 characters");
        }
        return key;
    }

    public record ClaimedJob(Job job, JobAttempt attempt, UUID leaseToken, Instant leaseExpiresAt) {
        public ClaimedJob(Job job, JobAttempt attempt) {
            this(job, attempt, UUID.randomUUID(), Instant.MAX);
        }
    }
    public record SubmissionResult(JobResponse response, boolean replayed) {}
}
