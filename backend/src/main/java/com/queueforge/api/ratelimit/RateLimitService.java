package com.queueforge.api.ratelimit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import com.queueforge.api.metrics.RelayMetrics;

@Service
public class RateLimitService {
    private static final String SCRIPT = """
            local current = redis.call('INCR', KEYS[1])
            if current == 1 then redis.call('EXPIRE', KEYS[1], ARGV[2]) end
            local ttl = redis.call('TTL', KEYS[1])
            local remaining = tonumber(ARGV[1]) - current
            if remaining < 0 then remaining = 0 end
            local allowed = 0
            if current <= tonumber(ARGV[1]) then allowed = 1 end
            return allowed .. ':' .. remaining .. ':' .. ttl
            """;

    private final StringRedisTemplate redisTemplate;
    private final DefaultRedisScript<String> script = new DefaultRedisScript<>(SCRIPT, String.class);
    private final long limit;
    private final long windowSeconds;
    private final boolean failOpen;
    private final RelayMetrics metrics;

    public RateLimitService(StringRedisTemplate redisTemplate, long limit, long windowSeconds, boolean failOpen) {
        this(redisTemplate, limit, windowSeconds, failOpen, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public RateLimitService(StringRedisTemplate redisTemplate,
                            @Value("${queueforge.rate-limit.requests-per-window:100}") long limit,
                            @Value("${queueforge.rate-limit.window-seconds:60}") long windowSeconds,
                            @Value("${queueforge.rate-limit.fail-open:false}") boolean failOpen,
                            RelayMetrics metrics) {
        this.redisTemplate = redisTemplate;
        this.limit = Math.max(1, limit);
        this.windowSeconds = Math.max(1, windowSeconds);
        this.failOpen = failOpen;
        this.metrics = metrics;
    }

    public RateLimitDecision check(UUID tenantId, UUID apiKeyId) {
        String key = "queueforge:rate-limit:" + tenantId + ":" + apiKeyId;
        try {
            String result = redisTemplate.execute(script, List.of(key), Long.toString(limit), Long.toString(windowSeconds));
            if (result == null) {
                throw new IllegalStateException("Redis rate-limit script returned no result");
            }
            String[] values = result.split(":");
            long reset = Instant.now().plusSeconds(Long.parseLong(values[2])).getEpochSecond();
            long retryAfter = Math.max(1, Long.parseLong(values[2]));
            boolean allowed = "1".equals(values[0]);
            if (!allowed && metrics != null) metrics.rateLimitRejected();
            return new RateLimitDecision(allowed, limit, Long.parseLong(values[1]), reset, retryAfter);
        } catch (RuntimeException exception) {
            if (failOpen) {
                return new RateLimitDecision(true, limit, limit, Instant.now().plusSeconds(windowSeconds).getEpochSecond(), 0);
            }
            throw new RateLimitUnavailableException("Rate limiting service is unavailable", exception);
        }
    }

    public static class RateLimitUnavailableException extends RuntimeException {
        public RateLimitUnavailableException(String message, Throwable cause) { super(message, cause); }
    }
}
