package com.finpay.exception;

/**
 * Thrown when an account refuses logins for a while after too many consecutive wrong passwords
 * (see {@link com.finpay.service.LoginAttemptService}). Mapped to HTTP 429 with {@code Retry-After}.
 */
public class AccountTemporarilyLockedException extends RuntimeException {

    private final long retryAfterSeconds;

    public AccountTemporarilyLockedException(long retryAfterSeconds) {
        super("Account temporarily locked for " + retryAfterSeconds + " seconds");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
