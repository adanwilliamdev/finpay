package com.finpay.security;

import com.finpay.repository.UserRepository;
import com.finpay.repository.WalletRepository;
import com.finpay.support.AbstractPostgresIntegrationTest;
import com.finpay.support.TestFixtures;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Against a real PostgreSQL: the "use once" guarantee is an atomic UPDATE ... RETURNING. */
@TestPropertySource(properties = "finpay.auth.refresh-token.reuse-grace-seconds=0")
class RefreshTokenServiceTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private RefreshTokenService service;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private WalletRepository walletRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private MeterRegistry meters;

    private String newUserId() {
        return new TestFixtures(userRepository, walletRepository).createAccount("0").user().getId();
    }

    @Test
    void rotationIssuesANewTokenForTheSameUser() {
        String userId = newUserId();
        String first = service.issue(userId);

        Optional<RefreshTokenService.Rotated> rotated = service.rotate(first);

        assertThat(rotated).isPresent();
        assertThat(rotated.get().userId()).isEqualTo(userId);
        assertThat(rotated.get().newToken()).isNotBlank().isNotEqualTo(first);
    }

    @Test
    void aTokenWorksOnlyOnce() {
        String first = service.issue(newUserId());

        assertThat(service.rotate(first)).isPresent();
        assertThat(service.rotate(first)).isEmpty();
    }

    @Test
    void reusingATokenRevokesTheWholeFamily() {
        String first = service.issue(newUserId());
        String second = service.rotate(first).orElseThrow().newToken();

        // The stolen (already used) token shows up again...
        assertThat(service.rotate(first)).isEmpty();

        // ...so the legitimate newest token is dead too.
        assertThat(service.rotate(second)).isEmpty();
    }

    private double reuseCount() {
        return meters.get("finpay.auth.refresh_token.reuse_detected").counter().count();
    }

    /** The counter behind the FinpayRefreshTokenReuseDetected alert (monitoring/alerts). */
    @Test
    void reuseOfAUsedTokenIsCountedForAlerting() {
        double before = reuseCount();
        String first = service.issue(newUserId());
        service.rotate(first).orElseThrow();

        assertThat(reuseCount()).isEqualTo(before); // a normal rotation is not a reuse

        assertThat(service.rotate(first)).isEmpty();

        assertThat(reuseCount()).isEqualTo(before + 1);
    }

    @Test
    void unknownTokensAreNotCountedAsReuse() {
        double before = reuseCount();

        assertThat(service.rotate("not-a-real-token")).isEmpty();

        assertThat(reuseCount()).isEqualTo(before);
    }

    @Test
    void unknownAndBlankTokensAreRejected() {
        assertThat(service.rotate("not-a-real-token")).isEmpty();
        assertThat(service.rotate("")).isEmpty();
        assertThat(service.rotate(null)).isEmpty();
    }

    @Test
    void expiredTokensAreRejected() {
        String token = service.issue(newUserId());
        jdbc.update("UPDATE refresh_tokens SET expires_at = now() - interval '1 minute' WHERE token_hash = ?",
                RefreshTokenService.hash(token));

        assertThat(service.rotate(token)).isEmpty();
    }

    @Test
    void onlyTheHashIsStored() {
        String token = service.issue(newUserId());

        Integer plain = jdbc.queryForObject("SELECT COUNT(*) FROM refresh_tokens WHERE token_hash = ?", Integer.class, token);
        Integer hashed = jdbc.queryForObject("SELECT COUNT(*) FROM refresh_tokens WHERE token_hash = ?", Integer.class,
                RefreshTokenService.hash(token));

        assertThat(plain).isZero();
        assertThat(hashed).isEqualTo(1);
    }

    @Test
    void logoutEndsTheWholeFamily() {
        String first = service.issue(newUserId());
        String second = service.rotate(first).orElseThrow().newToken();

        service.revokeFamilyOf(second);

        assertThat(service.rotate(second)).isEmpty();
    }

    @Test
    void revokeAllForUserEndsEverySession() {
        String userId = newUserId();
        String laptop = service.issue(userId);
        String phone = service.issue(userId);

        service.revokeAllForUser(userId);

        assertThat(service.rotate(laptop)).isEmpty();
        assertThat(service.rotate(phone)).isEmpty();
    }
}
