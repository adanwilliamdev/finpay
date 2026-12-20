package com.finpay.service;

import com.finpay.exception.AccountTemporarilyLockedException;
import com.finpay.observability.FinpayMetrics;
import com.finpay.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Per-ACCOUNT protection against password guessing.
 * <p>
 * The per-IP limiter in {@code RateLimitFilter} cannot stop an attacker who rotates addresses, and
 * it lives in memory. This counts consecutive wrong passwords per account in the database (so it
 * survives restarts and is shared by all instances) and, after {@code max-failures}, refuses logins
 * for a delay that doubles with every further failure, capped at {@code max-seconds}.
 * <p>
 * Design notes:
 * <ul>
 *   <li>The lockout is temporary and separate from {@code accountNonLocked} (an administrative
 *       flag that also kills existing sessions): someone who merely knows a victim's e-mail can
 *       delay the victim's NEXT login, but can never log them out or disable the account.</li>
 *   <li>A locked account is refused before the password is even checked, so a correct guess made
 *       during the lockout does not work either.</li>
 *   <li>Only wrong passwords count. Unknown e-mails are ignored (nothing to lock).</li>
 *   <li>Failures older than {@code failure-window-hours} are forgotten, so occasional typos spread
 *       over weeks never add up to a lockout.</li>
 *   <li>A burst of simultaneous attempts can slip past {@link #assertNotLocked} before the first
 *       failure is recorded; the per-IP limiter and BCrypt's cost bound how many.</li>
 * </ul>
 */
@Service
@Slf4j
public class LoginAttemptService {

    private final UserRepository userRepository;
    private final Clock clock;
    private final FinpayMetrics metrics;
    private final int maxFailures;
    private final Duration baseLock;
    private final Duration maxLock;
    private final Duration failureWindow;

    public LoginAttemptService(UserRepository userRepository,
                               Clock clock,
                               FinpayMetrics metrics,
                               @Value("${finpay.login-lockout.max-failures:5}") int maxFailures,
                               @Value("${finpay.login-lockout.base-seconds:30}") long baseSeconds,
                               @Value("${finpay.login-lockout.max-seconds:1800}") long maxSeconds,
                               @Value("${finpay.login-lockout.failure-window-hours:24}") long failureWindowHours) {
        if (maxFailures < 1) {
            throw new IllegalArgumentException("finpay.login-lockout.max-failures must be >= 1");
        }
        this.userRepository = userRepository;
        this.clock = clock;
        this.metrics = metrics;
        this.maxFailures = maxFailures;
        this.baseLock = Duration.ofSeconds(Math.max(1, baseSeconds));
        this.maxLock = Duration.ofSeconds(Math.max(1, maxSeconds));
        this.failureWindow = Duration.ofHours(Math.max(1, failureWindowHours));
    }

    /** @throws AccountTemporarilyLockedException while the account is serving a lockout. */
    @Transactional(readOnly = true)
    public void assertNotLocked(String email) {
        userRepository.findByEmail(email).ifPresent(user -> {
            Instant until = user.getLockoutUntil();
            Instant now = clock.instant();
            if (until != null && until.isAfter(now)) {
                // Round up so the client never retries a fraction of a second too early.
                long seconds = Math.max(1, Duration.between(now, until).plusMillis(999).toSeconds());
                throw new AccountTemporarilyLockedException(seconds);
            }
        });
    }

    /** Counts a wrong password; starts (or extends) a lockout once the threshold is reached. */
    @Transactional
    public void recordFailure(String email) {
        // Row lock: concurrent failures for the same account are counted one after another.
        userRepository.findByEmailForUpdate(email).ifPresent(user -> {
            Instant now = clock.instant();

            if (user.getLastFailedLoginAt() != null
                    && Duration.between(user.getLastFailedLoginAt(), now).compareTo(failureWindow) > 0) {
                user.setFailedLoginAttempts(0);
            }

            int attempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(attempts);
            user.setLastFailedLoginAt(now);

            if (attempts >= maxFailures) {
                Duration lock = lockDuration(attempts);
                Instant until = now.plus(lock);
                // Never shorten a lockout that a concurrent request already set.
                if (user.getLockoutUntil() == null || until.isAfter(user.getLockoutUntil())) {
                    user.setLockoutUntil(until);
                }
                metrics.accountLockout();
                log.warn("Account {} locked for {}s after {} consecutive failed logins",
                        user.getId(), lock.getSeconds(), attempts);
            }
            userRepository.save(user);
        });
    }

    /** A successful login clears the counters. */
    @Transactional
    public void recordSuccess(String email) {
        userRepository.findByEmail(email).ifPresent(user -> {
            if (user.getFailedLoginAttempts() != 0 || user.getLockoutUntil() != null
                    || user.getLastFailedLoginAt() != null) {
                user.setFailedLoginAttempts(0);
                user.setLockoutUntil(null);
                user.setLastFailedLoginAt(null);
                userRepository.save(user);
            }
        });
    }

    /** base, 2*base, 4*base, ... capped at max-seconds. */
    private Duration lockDuration(int attempts) {
        int exponent = Math.min(attempts - maxFailures, 20);
        long seconds = baseLock.getSeconds() * (1L << exponent);
        return Duration.ofSeconds(Math.min(seconds, maxLock.getSeconds()));
    }
}
