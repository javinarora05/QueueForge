package com.queueforge.api.handler;

import com.queueforge.api.job.Job;
import com.queueforge.api.retry.PermanentJobException;
import com.queueforge.api.retry.RetryableJobException;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class ProcessPaymentJobHandler implements JobHandler {
    @Override
    public Set<String> supportedTypes() {
        return Set.of("PROCESS_PAYMENT", "PAYMENT.PROCESS");
    }

    @Override
    public void execute(Job job) {
        if (!job.getPayload().isObject()) {
            throw new PermanentJobException("PROCESS_PAYMENT payload must be a JSON object");
        }
        if ("transient".equalsIgnoreCase(job.getPayload().path("simulateFailure").asText())) {
            throw new RetryableJobException("Simulated transient payment provider failure");
        }
        // Deliberately local and side-effect free for the demonstration milestone.
    }
}
