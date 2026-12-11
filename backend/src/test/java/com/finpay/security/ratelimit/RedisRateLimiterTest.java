package com.finpay.security.ratelimit;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RedisRateLimiterTest {

    /** Stands in for Redis: a counter per key, a fixed TTL, and a switch to simulate an outage. */
    private static final class FakeCounter implements RedisRateLimiter.Counter {
        final Map<String, Long> counts = new HashMap<>();
        final List<String> deleted = new ArrayList<>();
        long ttlMillis = 60_000L;
        boolean down;

        @Override
        public RedisRateLimiter.Hit increment(String key, long windowMillis) {
            if (down) {
                throw new IllegalStateException("redis down");
            }
            long count = counts.merge(key, 1L, Long::sum);
            return new RedisRateLimiter.Hit(count, ttlMillis);
        }

        @Override
        public void delete(String key) {
            if (down) {
                throw new IllegalStateException("redis down");
            }
            deleted.add(key);
            counts.remove(key);
        }
    }

    private final FakeCounter counter = new FakeCounter();
    private final RedisRateLimiter limiter = new RedisRateLimiter(counter, "login", 2, Duration.ofSeconds(60));

    @Test
    void allowsUpToTheLimitThenBlocks() {
        assertThat(limiter.tryAcquire("1.1.1.1").allowed()).isTrue();
        assertThat(limiter.tryAcquire("1.1.1.1").allowed()).isTrue();

        RateLimiter.Decision blocked = limiter.tryAcquire("1.1.1.1");

        assertThat(blocked.allowed()).isFalse();
        assertThat(blocked.retryAfterSeconds()).isEqualTo(60);
    }

    @Test
    void retryAfterComesFromTheRemainingTtlRoundedUp() {
        counter.ttlMillis = 12_500L;
        limiter.tryAcquire("k");
        limiter.tryAcquire("k");

        assertThat(limiter.tryAcquire("k").retryAfterSeconds()).isEqualTo(13);
    }

    @Test
    void keysAreIndependentAndNamespaced() {
        limiter.tryAcquire("a");
        limiter.tryAcquire("a");

        assertThat(limiter.tryAcquire("b").allowed()).isTrue();
        assertThat(counter.counts).containsKeys("finpay:rl:login:a", "finpay:rl:login:b");
    }

    @Test
    void resetDeletesTheSharedCounter() {
        limiter.tryAcquire("a");
        limiter.tryAcquire("a");
        assertThat(limiter.tryAcquire("a").allowed()).isFalse();

        limiter.reset("a");

        assertThat(counter.deleted).containsExactly("finpay:rl:login:a");
        assertThat(limiter.tryAcquire("a").allowed()).isTrue();
    }

    @Test
    void fallsBackToTheInMemoryLimiterWhenRedisFails() {
        counter.down = true;

        assertThat(limiter.tryAcquire("a").allowed()).isTrue();
        assertThat(limiter.tryAcquire("a").allowed()).isTrue();
        // Still protected: the per-instance fallback enforces the same limit.
        assertThat(limiter.tryAcquire("a").allowed()).isFalse();
    }

    @Test
    void resetDoesNotFailWhenRedisIsDown() {
        counter.down = true;
        limiter.tryAcquire("a");

        limiter.reset("a");

        assertThat(limiter.tryAcquire("a").allowed()).isTrue();
    }
}
