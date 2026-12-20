package com.finpay.security;

import com.finpay.observability.FinpayMetrics;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Rotating refresh tokens.
 * <ul>
 *   <li>The token is 256 random bits; only its SHA-256 hash is stored.</li>
 *   <li>Single use: a refresh marks the presented token as used and issues a new one in the same
 *       "family" (one family per login). The marking is one atomic {@code UPDATE}, so two
 *       concurrent refreshes with the same token cannot both win.</li>
 *   <li>Reuse detection: presenting a token that was already used means a copy exists somewhere,
 *       so the whole family is revoked and the legitimate user has to log in again. A short grace
 *       period ({@code reuse-grace-seconds}) tolerates a client retrying a lost response; inside it
 *       the request is only refused, the family is left alone.</li>
 *   <li>Lifetime: each token lives {@code ttl-days}, but never beyond
 *       {@code absolute-lifetime-days} after the login that started the family.</li>
 * </ul>
 * Plain JDBC, like {@link TokenBlacklist}: the statements are single, atomic and idempotent.
 */
@Service
@Slf4j
public class RefreshTokenService {

    /** A successful rotation: whose session it is and the replacement token (raw, to be sent once). */
    public record Rotated(String userId, String newToken) {
    }

    private record UsedRow(String userId, String familyId, Instant familyStartedAt) {
    }

    private record ReusedFamily(String familyId, String userId) {
    }

    private static final int TOKEN_BYTES = 32;

    private final JdbcTemplate jdbc;
    private final FinpayMetrics metrics;
    private final Duration ttl;
    private final Duration absoluteLifetime;
    private final Duration reuseGrace;
    private final SecureRandom random = new SecureRandom();

    public RefreshTokenService(
            JdbcTemplate jdbc,
            FinpayMetrics metrics,
            @Value("${finpay.auth.refresh-token.ttl-days:7}") long ttlDays,
            @Value("${finpay.auth.refresh-token.absolute-lifetime-days:30}") long absoluteLifetimeDays,
            @Value("${finpay.auth.refresh-token.reuse-grace-seconds:10}") long reuseGraceSeconds) {
        this.jdbc = jdbc;
        this.metrics = metrics;
        this.ttl = Duration.ofDays(ttlDays);
        this.absoluteLifetime = Duration.ofDays(absoluteLifetimeDays);
        this.reuseGrace = Duration.ofSeconds(reuseGraceSeconds);
    }

    /** Starts a new family (a login) and returns its first token. */
    public String issue(String userId) {
        Instant now = Instant.now();
        return insert(userId, UUID.randomUUID().toString(), now, now);
    }

    /**
     * Exchanges a valid token for a new one. Empty means the token cannot be used (unknown,
     * expired, already used); the caller turns that into a 401.
     * <p>
     * Returns normally even when it revokes a family after detecting reuse, so that revocation is
     * committed instead of being rolled back by an exception.
     */
    @Transactional
    public Optional<Rotated> rotate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        String hash = hash(rawToken);
        Instant now = Instant.now();

        List<UsedRow> rows = jdbc.query(
                "UPDATE refresh_tokens SET revoked_at = ? "
                        + "WHERE token_hash = ? AND revoked_at IS NULL AND expires_at > ? "
                        + "RETURNING user_id, family_id, family_started_at",
                (rs, i) -> new UsedRow(
                        rs.getString("user_id"),
                        rs.getString("family_id"),
                        rs.getObject("family_started_at", OffsetDateTime.class).toInstant()),
                utc(now), hash, utc(now));

        if (rows.isEmpty()) {
            detectReuse(hash, now);
            metrics.refreshRotation("rejected");
            return Optional.empty();
        }

        UsedRow used = rows.get(0);
        String next = insert(used.userId(), used.familyId(), used.familyStartedAt(), now);
        metrics.refreshRotation("rotated");
        return Optional.of(new Rotated(used.userId(), next));
    }

    /** Logout: ends the whole family of the presented token. Unknown tokens are ignored. */
    public void revokeFamilyOf(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        jdbc.update("UPDATE refresh_tokens SET revoked_at = ? WHERE revoked_at IS NULL AND family_id = "
                        + "(SELECT family_id FROM refresh_tokens WHERE token_hash = ?)",
                utc(Instant.now()), hash(rawToken));
    }

    /** Ends every session of a user (disabled or locked account). */
    public void revokeAllForUser(String userId) {
        jdbc.update("UPDATE refresh_tokens SET revoked_at = ? WHERE revoked_at IS NULL AND user_id = ?",
                utc(Instant.now()), userId);
    }

    /** Used tokens are kept until they would have expired: that is what makes reuse detectable. */
    @Scheduled(fixedDelay = 3_600_000L)
    public void purgeExpired() {
        try {
            int removed = jdbc.update("DELETE FROM refresh_tokens WHERE expires_at < ?", utc(Instant.now()));
            if (removed > 0) {
                log.debug("Purged {} expired refresh tokens", removed);
            }
        } catch (RuntimeException ex) {
            // Housekeeping must never take the scheduler down; it is retried next cycle.
            log.warn("Could not purge expired refresh tokens", ex);
        }
    }

    private void detectReuse(String hash, Instant now) {
        List<ReusedFamily> families = jdbc.query(
                "SELECT family_id, user_id FROM refresh_tokens WHERE token_hash = ? AND revoked_at IS NOT NULL AND revoked_at < ?",
                (rs, i) -> new ReusedFamily(rs.getString("family_id"), rs.getString("user_id")),
                hash, utc(now.minus(reuseGrace)));
        if (!families.isEmpty()) {
            ReusedFamily reused = families.get(0);
            int revoked = jdbc.update(
                    "UPDATE refresh_tokens SET revoked_at = ? WHERE revoked_at IS NULL AND family_id = ?",
                    utc(now), reused.familyId());
            // Counted even when nothing was left to revoke: a used token was presented again, so a
            // copy of it exists somewhere. This is what the FinpayRefreshTokenReuseDetected alert watches.
            metrics.refreshTokenReuseDetected();
            log.warn("SECURITY refresh token reuse detected: user={} family={} revokedActiveTokens={}",
                    reused.userId(), reused.familyId(), revoked);
        }
    }

    private String insert(String userId, String familyId, Instant familyStartedAt, Instant now) {
        String raw = newRawToken();
        Instant expiresAt = now.plus(ttl);
        Instant hardLimit = familyStartedAt.plus(absoluteLifetime);
        if (expiresAt.isAfter(hardLimit)) {
            expiresAt = hardLimit;
        }
        jdbc.update("INSERT INTO refresh_tokens (id, token_hash, user_id, family_id, family_started_at, expires_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                UUID.randomUUID().toString(), hash(raw), userId, familyId, utc(familyStartedAt), utc(expiresAt));
        return raw;
    }

    private String newRawToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
