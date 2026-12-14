package com.queueforge.api.queue;

import org.springframework.context.annotation.Configuration;

@Configuration
public class RedisStreamConfig {
    public static final String DEFAULT_STREAM_KEY = "queueforge:jobs";
    public static final String DEFAULT_CONSUMER_GROUP = "queueforge-workers";
}
