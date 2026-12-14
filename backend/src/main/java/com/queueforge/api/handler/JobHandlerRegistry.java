package com.queueforge.api.handler;

import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class JobHandlerRegistry {
    private final Map<String, JobHandler> handlers;

    public JobHandlerRegistry(java.util.List<JobHandler> jobHandlers) {
        this.handlers = jobHandlers.stream()
                .flatMap(handler -> handler.supportedTypes().stream().map(type -> Map.entry(normalize(type), handler)))
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    public JobHandler find(String type) {
        return handlers.get(normalize(type));
    }

    private String normalize(String type) {
        return type == null ? "" : type.trim().toUpperCase(Locale.ROOT);
    }
}
