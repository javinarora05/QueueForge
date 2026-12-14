package com.queueforge.api.worker;

import java.time.Instant;

public record WorkerStatusResponse(String workerId, int inFlight, Instant lastActivity) {
    public static WorkerStatusResponse from(WorkerHealthService.WorkerInfo worker) {
        return new WorkerStatusResponse(worker.workerId(), worker.inFlight(), worker.lastActivity());
    }
}
