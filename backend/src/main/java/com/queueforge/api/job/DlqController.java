package com.queueforge.api.job;

import com.queueforge.api.security.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/dlq")
public class DlqController {
    private final JobService jobService;

    public DlqController(JobService jobService) {
        this.jobService = jobService;
    }

    @GetMapping
    public Page<JobResponse> list(@RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return jobService.findDead(TenantContext.requireTenantId(),
                PageRequest.of(Math.max(page, 0), safeSize, Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    @PostMapping("/{jobId}/replay")
    public ResponseEntity<JobResponse> replay(@PathVariable UUID jobId) {
        UUID tenantId = TenantContext.requireTenantId();
        if (!jobService.replayDead(tenantId, jobId)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.accepted().body(jobService.findById(tenantId, jobId));
    }
}
