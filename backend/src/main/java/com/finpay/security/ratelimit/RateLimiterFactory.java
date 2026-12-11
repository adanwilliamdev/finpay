package com.finpay.security.ratelimit;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * Chooses where rate-limit counters live ({@code finpay.rate-limit.store}):
 * <ul>
 *   <li>{@code memory} (default): per instance, nothing else to run;</li>
 *   <li>{@code redis}: shared by all instances, required to scale the backend horizontally.</li>
 * </ul>
 */
@Component
public class RateLimiterFactory {

    private final String store;
    private final ObjectProvider<StringRedisTemplate> redis;

    public RateLimiterFactory(@Value("${finpay.rate-limit.store:memory}") String store,
                              ObjectProvider<StringRedisTemplate> redis) {
        this.store = store == null ? "memory" : store.trim().toLowerCase(java.util.Locale.ROOT);
        this.redis = redis;
        if (!this.store.equals("memory") && !this.store.equals("redis")) {
            throw new IllegalStateException(
                    "finpay.rate-limit.store (RATE_LIMIT_STORE) must be 'memory' or 'redis', was: " + store);
        }
    }

    public RateLimiter create(String name, int maxRequests, Duration window) {
        if (store.equals("redis")) {
            StringRedisTemplate template = redis.getIfAvailable();
            if (template == null) {
                throw new IllegalStateException(
                        "finpay.rate-limit.store=redis but no Redis connection is configured (REDIS_HOST).");
            }
            return new RedisRateLimiter(new RedisCounter(template), name, maxRequests, window);
        }
        return new RateLimiter(maxRequests, window);
    }

    /**
     * INCR + PEXPIRE in one Lua script, so the key can never be left without an expiry (a crash
     * between two separate commands would otherwise block that client forever).
     */
    static final class RedisCounter implements RedisRateLimiter.Counter {

        private static final String LUA = String.join("\n",
                "local count = redis.call('INCR', KEYS[1])",
                "if count == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end",
                "local ttl = redis.call('PTTL', KEYS[1])",
                "if ttl < 0 then",
                "  redis.call('PEXPIRE', KEYS[1], ARGV[1])",
                "  ttl = tonumber(ARGV[1])",
                "end",
                "return {count, ttl}");

        @SuppressWarnings("rawtypes")
        private static final DefaultRedisScript<List> SCRIPT = new DefaultRedisScript<>(LUA, List.class);

        private final StringRedisTemplate template;

        RedisCounter(StringRedisTemplate template) {
            this.template = template;
        }

        @Override
        public RedisRateLimiter.Hit increment(String key, long windowMillis) {
            List<?> result = template.execute(SCRIPT, List.of(key), String.valueOf(windowMillis));
            if (result == null || result.size() < 2) {
                throw new IllegalStateException("Unexpected reply from the Redis rate-limit script");
            }
            return new RedisRateLimiter.Hit(((Number) result.get(0)).longValue(), ((Number) result.get(1)).longValue());
        }

        @Override
        public void delete(String key) {
            template.delete(key);
        }
    }
}
