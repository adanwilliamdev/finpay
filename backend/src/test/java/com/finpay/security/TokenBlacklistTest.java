package com.finpay.security;

import com.finpay.support.AbstractPostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * The blacklist is stored in PostgreSQL (table revoked_tokens), so these run against the real
 * database. They are skipped, like the other integration tests, when Docker is not available.
 */
class TokenBlacklistTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private TokenBlacklist blacklist;
    @Autowired
    private JdbcTemplate jdbc;

    private static String id() {
        return "jti-" + UUID.randomUUID();
    }

    @Test
    void revokedTokenIsReportedAsRevoked() {
        String revoked = id();
        blacklist.revoke(revoked, Instant.now().plusSeconds(60));

        assertThat(blacklist.isRevoked(revoked)).isTrue();
        assertThat(blacklist.isRevoked(id())).isFalse();
    }

    @Test
    void revocationSurvivesANewInstanceBecauseItLivesInTheDatabase() {
        String revoked = id();
        blacklist.revoke(revoked, Instant.now().plusSeconds(60));

        // What a restarted (or second) instance of the application would see.
        TokenBlacklist freshInstance = new TokenBlacklist(jdbc);

        assertThat(freshInstance.isRevoked(revoked)).isTrue();
    }

    @Test
    void revokingTheSameTokenTwiceIsHarmless() {
        String revoked = id();
        Instant expiry = Instant.now().plusSeconds(60);

        blacklist.revoke(revoked, expiry);

        assertThatCode(() -> blacklist.revoke(revoked, expiry)).doesNotThrowAnyException();
        assertThat(blacklist.isRevoked(revoked)).isTrue();
    }

    @Test
    void tokensWithoutIdAreNeverRevoked() {
        long before = blacklist.size();

        blacklist.revoke(null, Instant.now().plusSeconds(60));

        assertThat(blacklist.isRevoked(null)).isFalse();
        assertThat(blacklist.size()).isEqualTo(before);
    }

    @Test
    void purgeRemovesOnlyExpiredEntries() {
        String expired = id();
        String active = id();
        blacklist.revoke(expired, Instant.now().minusSeconds(1));
        blacklist.revoke(active, Instant.now().plusSeconds(60));

        blacklist.purgeExpired();

        assertThat(blacklist.isRevoked(expired)).isFalse();
        assertThat(blacklist.isRevoked(active)).isTrue();
    }
}
