package com.queueforge.api.queue;

public record QueueStatsResponse(
        String stream,
        String consumerGroup,
        long streamLength,
        long pendingMessages,
        int activeWorkers,
        long consumed,
        long completed,
        long failed,
        long recovered
) {
}
