package com.queueforge.api.retry;

import com.queueforge.api.job.JobService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class RetryScheduler {
    private static final Logger log = LoggerFactory.getLogger(RetryScheduler.class);
    private final JobService jobService;

    public RetryScheduler(JobService jobService) {
        this.jobService = jobService;
    }

    @Scheduled(fixedDelayString = "${queueforge.retry.scheduler-interval-ms:1000}")
    public void releaseDueRetries() {
        try {
            int released = jobService.releaseDueRetries();
            if (released > 0) {
                log.info("Released due retry jobs count={}", released);
            }
        } catch (RuntimeException exception) {
            log.warn("Retry scheduler could not release due jobs", exception);
        }
    }
}
