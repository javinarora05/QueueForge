package com.queueforge.api.metrics;

import com.queueforge.api.security.TenantContext;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/metrics")
public class MetricsController {
    private final RelayMetrics relayMetrics;
    private final MeterRegistry registry;

    public MetricsController(RelayMetrics relayMetrics, MeterRegistry registry) {
        this.relayMetrics = relayMetrics; this.registry = registry;
    }

    @GetMapping
    public Map<String, Object> metrics() {
        TenantContext.requireTenantId();
        RelayMetrics.Snapshot snapshot = relayMetrics.snapshot();
        var http = registry.find("http.server.requests").timer();
        return Map.of("jobs", snapshot, "api", Map.of(
                "requestCount", http == null ? 0 : http.count(),
                "averageRequestMillis", http == null ? 0 : http.mean(java.util.concurrent.TimeUnit.MILLISECONDS)),
                "source", "live-micrometer-and-database-gauges");
    }
}
