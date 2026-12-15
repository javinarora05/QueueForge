package com.queueforge.api.job;

import com.queueforge.api.security.TenantContext;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/jobs")
public class JobController {

    private final JobService jobService;

    public JobController(JobService jobService) {
        this.jobService = jobService;
    }

    @PostMapping
    public ResponseEntity<JobResponse> submit(@Valid @RequestBody CreateJobRequest request,
                                              @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        JobService.SubmissionResult result = jobService.submit(request, TenantContext.requireTenantId(), idempotencyKey);
        ResponseEntity.BodyBuilder builder = result.replayed() ? ResponseEntity.ok() : ResponseEntity.accepted();
        return builder.header("Idempotent-Replay", Boolean.toString(result.replayed()))
                .location(URI.create("/api/v1/jobs/" + result.response().id()))
                .body(result.response());
    }

    @GetMapping
    public Page<JobResponse> list(@RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "20") int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        return jobService.findAll(TenantContext.requireTenantId(), PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    @GetMapping("/{id}")
    public JobResponse get(@PathVariable UUID id) {
        return jobService.findById(TenantContext.requireTenantId(), id);
    }

    @GetMapping("/dead")
    public Page<JobResponse> dead(@RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "20") int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        return jobService.findDead(TenantContext.requireTenantId(), PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    @GetMapping("/{id}/attempts")
    public java.util.List<JobAttemptResponse> attempts(@PathVariable UUID id) {
        return jobService.findAttempts(TenantContext.requireTenantId(), id).stream().map(JobAttemptResponse::from).toList();
    }

    @PostMapping("/{id}/cancel")
    public JobResponse cancel(@PathVariable UUID id) {
        if (!jobService.cancel(TenantContext.requireTenantId(), id)) {
            throw new IllegalStateException("Job cannot be cancelled in its current state: " + id);
        }
        return jobService.findById(TenantContext.requireTenantId(), id);
    }
}
