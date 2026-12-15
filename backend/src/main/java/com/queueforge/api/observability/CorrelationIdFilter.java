package com.queueforge.api.observability;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

@Component
public class CorrelationIdFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String correlationId = request.getHeader("X-Correlation-Id");
        if (correlationId == null || correlationId.isBlank() || correlationId.length() > 100) correlationId = UUID.randomUUID().toString();
        String traceId = traceId(request.getHeader("traceparent"));
        MDC.put("correlationId", correlationId);
        MDC.put("traceId", traceId == null ? correlationId : traceId);
        response.setHeader("X-Correlation-Id", correlationId);
        try { chain.doFilter(request, response); }
        finally { MDC.remove("correlationId"); MDC.remove("traceId"); }
    }

    private String traceId(String traceparent) {
        if (traceparent == null) return null;
        String[] parts = traceparent.split("-");
        return parts.length == 4 && parts[1].matches("[0-9a-fA-F]{32}") ? parts[1] : null;
    }
}
