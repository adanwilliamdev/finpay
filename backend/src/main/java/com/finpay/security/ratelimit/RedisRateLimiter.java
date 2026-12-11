package com.finpay.security.ratelimit;

import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Fixed-window limiter whose counters live in Redis, so the limit is shared by every backend
 * instance (the in-memory {@link RateLimiter} counts per instance: with N replicas an attacker
 * would get N times the budget) and survives a restart.
 * <p>
 * Availability over strictness: if Redis cannot be reached the request is decided by a per-instance
 * in-memory limiter instead of failing the login/transaction endpoints. Protection degrades to the
 * old behaviour; it never turns into an outage.
 * <p>
 * Extends {@link RateLimiter} only so the filters can use either interchangeably; the in-memory
 * state of the parent is not used.
 */
@Slf4j
public class RedisRateLimiter extends RateLimiter {

    /** Result of one atomic increment: the new counter value and the key's remaining time to live. */
    public record Hit(long count, long ttlMillis) {
    }

    /** The only things needed from Redis; a seam so the logic is testable without a server. */
    public interface Counter {

        /** Atomically adds one to the key, starting a {@code windowMillis} expiry when it is new. */
        Hit increment(String key, long windowMillis);

        void delete(String key);
    }

    private static final long WARN_EVERY_MILLIS = 30_000L;

    private final Counter counter;
    private final String keyPrefix;
    private final int maxRequests;
    private final long windowMillis;
    private final RateLimiter fallback;
    private final AtomicLong lastWarnAt = new AtomicLong(0);

    public RedisRateLimiter(Counter counter, String name, int maxRequests, Duration window) {
        super(maxRequests, window);
        this.counter = counter;
        this.keyPrefix = "finpay:rl:" + name + ":";
        this.maxRequests = maxRequests;
        this.windowMillis = window.toMillis();
        this.fallback = new RateLimiter(maxRequests, window);
    }

    @Override
    public Decision tryAcquire(String key) {
        try {
            Hit hit = counter.increment(keyPrefix + key, windowMillis);
            if (hit.count() <= maxRequests) {
                return Decision.ALLOWED;
            }
            long ttl = hit.ttlMillis() > 0 ? hit.ttlMillis() : windowMillis;
            return new Decision(false, Math.max(1, (ttl + 999) / 1000));
        } catch (RuntimeException ex) {
            warnRedisDown(ex);
            return fallback.tryAcquire(key);
        }
    }

    @Override
    public void reset(String key) {
        fallback.reset(key);
        try {
            counter.delete(keyPrefix + key);
        } catch (RuntimeException ex) {
            warnRedisDown(ex);
        }
    }

    /** Redis expires its own keys; only the fallback map needs cleaning. */
    @Override
    public int purgeExpired() {
        return fallback.purgeExpired();
    }

    @Override
    public int size() {
        return fallback.size();
    }

    /** One warning per 30 s instead of one per request while Redis is down. */
    private void warnRedisDown(RuntimeException ex) {
        long now = System.currentTimeMillis();
        long last = lastWarnAt.get();
        if (now - last >= WARN_EVERY_MILLIS && lastWarnAt.compareAndSet(last, now)) {
            log.warn("Redis rate limiter unavailable, using the per-instance in-memory limiter: {}", ex.toString());
        }
    }
}
