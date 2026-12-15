package com.queueforge.api.handler;

import com.queueforge.api.job.Job;
import com.queueforge.api.retry.PermanentJobException;
import com.queueforge.api.retry.RetryableJobException;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

@Component
public class SendEmailJobHandler implements JobHandler {
    @Override
    public Set<String> supportedTypes() {
        return Set.of("SEND_EMAIL", "EMAIL.SEND");
    }

    @Override
    public void execute(Job job) {
        requireObjectPayload(job);
    }

    private void requireObjectPayload(Job job) {
        if (!job.getPayload().isObject()) {
            throw new PermanentJobException("SEND_EMAIL payload must be a JSON object");
        }
        if (job.getPayload().path("to").asText("").isBlank()) {
            throw new PermanentJobException("SEND_EMAIL payload requires a to field");
        }
        if ("transient".equalsIgnoreCase(job.getPayload().path("simulateFailure").asText())) {
            throw new RetryableJobException("Simulated transient email provider failure");
        }
    }
}
