package com.finpay.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Server-side list of revoked tokens (by {@code jti}), filled on logout.
 * <p>
 * Stored in the {@code revoked_tokens} table, so a revocation survives a restart and is seen by
 * every instance. (It used to be an in-memory map: restarting the backend silently made every
 * logged-out token valid again.)
 * <p>
 * An entry only has to live until the token would have expired anyway, so expired rows are
 * purged periodically and the table never grows without bound.
 * <p>
 * Plain JDBC on purpose: two single-statement operations that must be atomic and idempotent
 * ({@code ON CONFLICT DO NOTHING}) gain nothing from an entity, and a double logout must not fail.
 * <p>
 * Cost: {@link #isRevoked} is one primary-key lookup per authenticated request. If that ever
 * matters, put a short-lived cache in front of it.
 */
@Component
@Slf4j
public class TokenBlacklist {

    private final JdbcTemplate jdbc;

    public TokenBlacklist(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void revoke(String tokenId, Instant expiresAt) {
        if (tokenId == null || expiresAt == null) {
            return;
        }
        jdbc.update("INSERT INTO revoked_tokens (token_id, expires_at) VALUES (?, ?) "
                        + "ON CONFLICT (token_id) DO NOTHING",
                tokenId, utc(expiresAt));
    }

    /** Tokens without a jti (issued before revocation existed) are never considered revoked. */
    public boolean isRevoked(String tokenId) {
        if (tokenId == null) {
            return false;
        }
        Boolean revoked = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM revoked_tokens WHERE token_id = ?)", Boolean.class, tokenId);
        return Boolean.TRUE.equals(revoked);
    }

    public long size() {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM revoked_tokens", Long.class);
        return count == null ? 0 : count;
    }

    @Scheduled(fixedDelay = 600_000L)
    public void purgeExpired() {
        try {
            int removed = jdbc.update("DELETE FROM revoked_tokens WHERE expires_at < ?", utc(Instant.now()));
            if (removed > 0) {
                log.debug("Purged {} expired revoked tokens", removed);
            }
        } catch (RuntimeException ex) {
            // A failed housekeeping run must never take the scheduler down; it is retried next cycle.
            log.warn("Could not purge expired revoked tokens", ex);
        }
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
