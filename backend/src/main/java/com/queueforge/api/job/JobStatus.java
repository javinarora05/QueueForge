package com.queueforge.api.job;

public enum JobStatus {
    QUEUED,
    PROCESSING,
    RETRY_SCHEDULED,
    COMPLETED,
    FAILED,
    DEAD,
    CANCELLED
}
