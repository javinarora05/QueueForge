package com.queueforge.api.ratelimit;

import com.queueforge.api.security.TenantPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public class RateLimitFilter extends OncePerRequestFilter {
    private final RateLimitService rateLimitService;

    public RateLimitFilter(RateLimitService rateLimitService) {
        this.rateLimitService = rateLimitService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (request.getMethod().equalsIgnoreCase("OPTIONS") || request.getRequestURI().startsWith("/actuator")
                || request.getRequestURI().startsWith("/swagger") || request.getRequestURI().startsWith("/v3/api-docs")
                || request.getRequestURI().equals("/api/v1/bootstrap")) {
            filterChain.doFilter(request, response);
            return;
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof TenantPrincipal principal)) {
            filterChain.doFilter(request, response);
            return;
        }
        RateLimitDecision decision;
        try {
            decision = rateLimitService.check(principal.tenantId(), principal.apiKeyId());
        } catch (RateLimitService.RateLimitUnavailableException exception) {
            response.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE, "Rate limiting service unavailable");
            return;
        }
        response.setHeader("X-RateLimit-Limit", Long.toString(decision.limit()));
        response.setHeader("X-RateLimit-Remaining", Long.toString(decision.remaining()));
        response.setHeader("X-RateLimit-Reset", Long.toString(decision.resetEpochSeconds()));
        if (!decision.allowed()) {
            response.setHeader("Retry-After", Long.toString(decision.retryAfterSeconds()));
            response.sendError(429, "Rate limit exceeded");
            return;
        }
        filterChain.doFilter(request, response);
    }
}
