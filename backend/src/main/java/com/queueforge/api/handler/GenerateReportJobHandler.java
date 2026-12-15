package com.queueforge.api.handler;

import com.queueforge.api.job.Job;
import com.queueforge.api.retry.PermanentJobException;
import com.queueforge.api.retry.RetryableJobException;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class GenerateReportJobHandler implements JobHandler {
    @Override
    public Set<String> supportedTypes() {
        return Set.of("GENERATE_REPORT", "REPORT.GENERATE");
    }

    @Override
    public void execute(Job job) {
        if (!job.getPayload().isObject()) {
            throw new PermanentJobException("GENERATE_REPORT payload must be a JSON object");
        }
        if ("transient".equalsIgnoreCase(job.getPayload().path("simulateFailure").asText())) {
            throw new RetryableJobException("Simulated transient report dependency failure");
        }
    }
}
