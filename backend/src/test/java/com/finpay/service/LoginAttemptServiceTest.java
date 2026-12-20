package com.finpay.service;

import com.finpay.entity.User;
import com.finpay.exception.AccountTemporarilyLockedException;
import com.finpay.observability.FinpayMetrics;
import com.finpay.repository.UserRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Pure unit tests (no Spring context, no Docker): 3 failures lock, base 30s, cap 100s, 24h window. */
class LoginAttemptServiceTest {

    private static final String EMAIL = "user@example.com";

    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T10:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final UserRepository repository = mock(UserRepository.class);
    private final MutableClock clock = new MutableClock();
    private final User user = User.builder().email(EMAIL).password("x").fullName("User Test").build();
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final LoginAttemptService service =
            new LoginAttemptService(repository, clock, new FinpayMetrics(meters), 3, 30, 100, 24);

    LoginAttemptServiceTest() {
        when(repository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(repository.findByEmailForUpdate(EMAIL)).thenReturn(Optional.of(user));
    }

    private void fail(int times) {
        for (int i = 0; i < times; i++) {
            service.recordFailure(EMAIL);
        }
    }

    private long lockedSeconds() {
        try {
            service.assertNotLocked(EMAIL);
        } catch (AccountTemporarilyLockedException ex) {
            return ex.getRetryAfterSeconds();
        }
        throw new AssertionError("expected the account to be locked");
    }

    private double lockoutsCounted() {
        return meters.get("finpay.auth.lockouts").counter().count();
    }

    @Test
    void everyLockoutIsCounted() {
        fail(2);
        assertThat(lockoutsCounted()).isEqualTo(0.0);

        fail(1); // the threshold (3) is reached: the account is locked
        assertThat(lockoutsCounted()).isEqualTo(1.0);

        fail(1); // one more wrong password extends the lockout, which counts again
        assertThat(lockoutsCounted()).isEqualTo(2.0);
    }

    @Test
    void failuresBelowTheThresholdDoNotLock() {
        fail(2);

        assertThat(user.getFailedLoginAttempts()).isEqualTo(2);
        assertThat(user.getLockoutUntil()).isNull();
        assertThatCode(() -> service.assertNotLocked(EMAIL)).doesNotThrowAnyException();
    }

    @Test
    void reachingTheThresholdLocksForTheBaseDuration() {
        fail(3);

        assertThat(lockedSeconds()).isEqualTo(30);
    }

    @Test
    void lockoutEndsOnItsOwn() {
        fail(3);

        clock.advance(Duration.ofSeconds(31));

        assertThatCode(() -> service.assertNotLocked(EMAIL)).doesNotThrowAnyException();
    }

    @Test
    void eachFurtherFailureDoublesTheLockUpToTheCap() {
        fail(3);
        clock.advance(Duration.ofSeconds(31));
        fail(1);
        assertThat(lockedSeconds()).isEqualTo(60);

        clock.advance(Duration.ofSeconds(61));
        fail(1);
        // 30 * 4 = 120 would exceed the 100s cap.
        assertThat(lockedSeconds()).isEqualTo(100);
    }

    @Test
    void retryAfterIsRoundedUp() {
        fail(3);

        clock.advance(Duration.ofMillis(29_500));

        assertThat(lockedSeconds()).isEqualTo(1);
    }

    @Test
    void successfulLoginClearsEverything() {
        fail(2);

        service.recordSuccess(EMAIL);

        assertThat(user.getFailedLoginAttempts()).isZero();
        assertThat(user.getLockoutUntil()).isNull();
        assertThat(user.getLastFailedLoginAt()).isNull();
    }

    @Test
    void oldFailuresAreForgotten() {
        fail(2);

        clock.advance(Duration.ofHours(25));
        fail(1);

        assertThat(user.getFailedLoginAttempts()).isEqualTo(1);
        assertThat(user.getLockoutUntil()).isNull();
    }

    @Test
    void unknownEmailIsIgnored() {
        when(repository.findByEmailForUpdate("nobody@example.com")).thenReturn(Optional.empty());

        assertThatCode(() -> service.recordFailure("nobody@example.com")).doesNotThrowAnyException();
        assertThatCode(() -> service.assertNotLocked("nobody@example.com")).doesNotThrowAnyException();
        verify(repository, never()).save(any());
    }

    @Test
    void thresholdMustBePositive() {
        assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(() -> new LoginAttemptService(repository, clock, new FinpayMetrics(meters), 0, 30, 100, 24));
    }
}
