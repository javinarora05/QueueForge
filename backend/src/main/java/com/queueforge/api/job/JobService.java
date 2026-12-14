package com.queueforge.api.job;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.queueforge.api.outbox.OutboxEvent;
import com.queueforge.api.outbox.OutboxEventRepository;
import com.queueforge.api.retry.RetryPolicy;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    public JobService(JobRepository jobRepository, OutboxEventRepository outboxEventRepository,
                      JobAttemptRepository attemptRepository, ObjectMapper objectMapper,
                      RetryPolicy retryPolicy) {
        this.jobRepository = jobRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.attemptRepository = attemptRepository;
        this.objectMapper = objectMapper;
        this.retryPolicy = retryPolicy;
    }

    @Transactional
    public JobResponse submit(CreateJobRequest request) {
        UUID jobId = UUID.randomUUID();
        Job job = new Job(jobId, request.type(), request.payload(), request.effectivePriority(),
                request.effectiveMaxAttempts(retryPolicy.defaultMaxAttempts()), request.effectiveScheduledAt());
        jobRepository.save(job);
        outboxEventRepository.save(new OutboxEvent(UUID.randomUUID(), jobId, "JOB_SUBMITTED", serialize(job)));
        return JobResponse.from(job);
    }

    @Transactional(readOnly = true)
    public Page<JobResponse> findAll(Pageable pageable) {
        return jobRepository.findAllByOrderByCreatedAtDesc(pageable).map(JobResponse::from);
    }

    @Transactional(readOnly = true)
    public JobResponse findById(UUID id) {
        return jobRepository.findById(id).map(JobResponse::from)
                .orElseThrow(() -> new EntityNotFoundException("Job not found: " + id));
    }

    @Transactional
    public Optional<ClaimedJob> claim(UUID jobId, String workerId) {
        Instant startedAt = Instant.now();
        if (jobRepository.claimQueuedJob(jobId, workerId, startedAt) != 1) {
            return Optional.empty();
        }
        Job job = jobRepository.findById(jobId).orElseThrow();
        JobAttempt attempt = attemptRepository.save(new JobAttempt(UUID.randomUUID(), jobId,
                job.getExecutionAttempts(), workerId, startedAt));
        return Optional.of(new ClaimedJob(job, attempt));
    }

    @Transactional
    public boolean complete(ClaimedJob claimedJob) {
        Instant finishedAt = Instant.now();
        if (jobRepository.completeClaimedJob(claimedJob.job().getId(), claimedJob.attempt().getWorkerId(), finishedAt) != 1) {
            return false;
        }
        if (attemptRepository.markSucceeded(claimedJob.attempt().getId(), finishedAt,
                Duration.between(claimedJob.attempt().getStartedAt(), finishedAt).toMillis()) != 1) {
            throw new IllegalStateException("Unable to persist successful job attempt " + claimedJob.attempt().getId());
        }
        return true;
    }

    @Transactional(readOnly = true)
    public Page<JobResponse> findDead(Pageable pageable) {
        return jobRepository.findByStatusOrderByCreatedAtDesc(JobStatus.DEAD, pageable).map(JobResponse::from);
    }

    @Transactional(readOnly = true)
    public java.util.List<JobAttempt> findAttempts(UUID jobId) {
        if (!jobRepository.existsById(jobId)) {
            throw new EntityNotFoundException("Job not found: " + jobId);
        }
        return attemptRepository.findByJobId(jobId, Sort.by(Sort.Direction.ASC, "attemptNumber"));
    }

    @Transactional
    public boolean cancel(UUID jobId) {
        return jobRepository.cancelQueuedOrRetry(jobId, Instant.now()) == 1;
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
    public int requeueStaleJobs(java.time.Duration leaseDuration) {
        Instant now = Instant.now();
        return jobRepository.requeueStaleJobs(now.minus(leaseDuration), now,
                "Worker lease expired; job returned to the queue");
    }

    private String serialize(Job job) {
        try {
            return objectMapper.writeValueAsString(new JobEventPayload(job.getId(), job.getType(), job.getPayload(), job.getPriority(), job.getMaxAttempts(), job.getScheduledAt()));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize job outbox event", exception);
        }
    }

    public record ClaimedJob(Job job, JobAttempt attempt) {}
}
