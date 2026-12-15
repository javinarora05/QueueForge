package com.queueforge.api.security;

import com.queueforge.api.apikey.ApiKeyService;
import com.queueforge.api.metrics.RelayMetrics;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {
    private final ApiKeyService apiKeyService;
    private final RelayMetrics metrics;

    public ApiKeyAuthenticationFilter(ApiKeyService apiKeyService) {
        this(apiKeyService, null);
    }

    public ApiKeyAuthenticationFilter(ApiKeyService apiKeyService, RelayMetrics metrics) {
        this.apiKeyService = apiKeyService;
        this.metrics = metrics;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String rawKey = request.getHeader("X-API-Key");
        if (rawKey == null || rawKey.isBlank()) {
            String authorization = request.getHeader("Authorization");
            if (authorization != null && authorization.startsWith("Bearer ")) {
                rawKey = authorization.substring("Bearer ".length()).trim();
            }
        }
        if (rawKey != null && !rawKey.isBlank()) {
            try {
                ApiKeyService.TenantPrincipalData data = apiKeyService.authenticate(rawKey);
                TenantPrincipal principal = new TenantPrincipal(data.tenantId(), data.apiKeyId());
                SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken(principal, null, List.of()));
            } catch (BadCredentialsException ignored) {
                if (metrics != null) metrics.authenticationFailure();
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }
}
