package com.queueforge.api.worker;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

@Component("worker")
public class WorkerHealthIndicator implements HealthIndicator {
    private final WorkerHealthService workerHealth;

    public WorkerHealthIndicator(WorkerHealthService workerHealth) { this.workerHealth = workerHealth; }

    @Override
    public Health health() {
        int active = workerHealth.activeWorkerCount();
        if (active == 0) return Health.down().withDetail("activeWorkers", 0).build();
        return Health.up().withDetail("activeWorkers", active).build();
    }
}
