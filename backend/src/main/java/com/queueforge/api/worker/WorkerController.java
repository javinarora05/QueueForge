package com.queueforge.api.worker;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/workers")
public class WorkerController {
    private final WorkerHealthService healthService;

    public WorkerController(WorkerHealthService healthService) {
        this.healthService = healthService;
    }

    @GetMapping
    public List<WorkerStatusResponse> list() {
        return healthService.workers().stream().map(WorkerStatusResponse::from).toList();
    }
}
