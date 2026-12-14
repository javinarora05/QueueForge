package com.queueforge.api.handler;

import com.queueforge.api.job.Job;

import java.util.Set;

public interface JobHandler {
    Set<String> supportedTypes();

    void execute(Job job) throws Exception;
}
