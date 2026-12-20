package com.finpay.observability;

import com.finpay.exception.CurrencyMismatchException;
import com.finpay.exception.InsufficientBalanceException;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * Business metrics, exported to Prometheus through {@code /api/actuator/prometheus}.
 * <p>
 * Names are dot-separated here and become snake_case with a {@code _total} suffix for counters in
 * Prometheus (e.g. {@code finpay.auth.lockouts} -> {@code finpay_auth_lockouts_total}).
 * <ul>
 *   <li>{@code finpay.transactions.completed{type}}: money movements that committed.</li>
 *   <li>{@code finpay.transactions.rejected{type,reason}}: attempts refused by a business rule
 *       (the ones recorded in the audit trail as {@code *_FAILED}).</li>
 *   <li>{@code finpay.money.movement.duration{type,outcome}}: how long deposit / withdrawal /
 *       transfer / reversal took in the service layer, wallet lock waits included; histogram buckets
 *       are published so Prometheus can compute percentiles.</li>
 *   <li>{@code finpay.auth.lockouts}: an account was locked after too many wrong passwords.</li>
 *   <li>{@code finpay.auth.login.attempts{outcome}}: success, bad_credentials, locked_out, rejected.</li>
 *   <li>{@code finpay.auth.refresh_token.reuse_detected}: an already-used refresh token was presented
 *       again (a stolen copy is in circulation); its whole session was revoked.</li>
 *   <li>{@code finpay.auth.refresh_token.rotations{outcome}}: rotated or rejected.</li>
 * </ul>
 * Every series is registered up front with value 0. Prometheus' {@code increase()} cannot see the
 * first increment of a series that did not exist before, so an alert on "a reuse happened" would
 * miss the very first one otherwise.
 * <p>
 * Tag values are a small closed set on purpose (never a user, wallet or token id): that keeps the
 * number of time series bounded.
 */
@Component
public class FinpayMetrics {

    public static final List<String> MONEY_TYPES = List.of("DEPOSIT", "WITHDRAWAL", "TRANSFER", "REVERSAL");

    public static final String REASON_INSUFFICIENT_BALANCE = "insufficient_balance";
    public static final String REASON_CURRENCY_MISMATCH = "currency_mismatch";
    public static final String REASON_WALLET_INACTIVE = "wallet_inactive";
    public static final String REASON_REVERSAL_NOT_ALLOWED = "reversal_not_allowed";
    public static final String REASON_OTHER = "other";

    public static final String OUTCOME_COMPLETED = "completed";
    public static final String OUTCOME_REJECTED = "rejected";
    public static final String OUTCOME_REPLAYED = "replayed";
    public static final String OUTCOME_ERROR = "error";

    private static final List<String> REJECTION_REASONS = List.of(
            REASON_INSUFFICIENT_BALANCE, REASON_CURRENCY_MISMATCH, REASON_WALLET_INACTIVE,
            REASON_REVERSAL_NOT_ALLOWED, REASON_OTHER);
    private static final List<String> LOGIN_OUTCOMES = List.of("success", "bad_credentials", "locked_out", "rejected");
    private static final List<String> REFRESH_OUTCOMES = List.of("rotated", "rejected");

    private final MeterRegistry registry;

    public FinpayMetrics(MeterRegistry registry) {
        this.registry = registry;

        for (String type : MONEY_TYPES) {
            completedCounter(type);
            for (String reason : REJECTION_REASONS) {
                rejectedCounter(type, reason);
            }
        }
        lockoutCounter();
        reuseCounter();
        LOGIN_OUTCOMES.forEach(this::loginCounter);
        REFRESH_OUTCOMES.forEach(this::refreshCounter);
    }

    // ---- money movements ------------------------------------------------------------------------

    public void transactionCompleted(String type) {
        completedCounter(type).increment();
    }

    public void transactionRejected(String type, String reason) {
        rejectedCounter(type, reason).increment();
    }

    public Timer.Sample startTimer() {
        return Timer.start(registry);
    }

    public void stopMoneyTimer(Timer.Sample sample, String type, String outcome) {
        sample.stop(Timer.builder("finpay.money.movement.duration")
                .description("Time spent moving money (deposit, withdrawal, transfer, reversal)")
                .tag("type", type)
                .tag("outcome", outcome)
                .publishPercentileHistogram()
                .minimumExpectedValue(Duration.ofMillis(5))
                .maximumExpectedValue(Duration.ofSeconds(10))
                .register(registry));
    }

    /**
     * Maps the exception behind a rejected movement to a metric label. Only the reasons the money
     * code actually raises get their own value; anything else is "other".
     */
    public static String rejectionReason(RuntimeException reason) {
        if (reason instanceof InsufficientBalanceException) {
            return REASON_INSUFFICIENT_BALANCE;
        }
        if (reason instanceof CurrencyMismatchException) {
            return REASON_CURRENCY_MISMATCH;
        }
        if (reason instanceof IllegalStateException) {
            // requireActive(): the source or destination wallet is blocked or closed.
            return REASON_WALLET_INACTIVE;
        }
        return REASON_OTHER;
    }

    // ---- authentication -------------------------------------------------------------------------

    public void accountLockout() {
        lockoutCounter().increment();
    }

    public void loginAttempt(String outcome) {
        loginCounter(outcome).increment();
    }

    public void refreshTokenReuseDetected() {
        reuseCounter().increment();
    }

    public void refreshRotation(String outcome) {
        refreshCounter(outcome).increment();
    }

    // ---- meters ---------------------------------------------------------------------------------

    private Counter completedCounter(String type) {
        return Counter.builder("finpay.transactions.completed")
                .description("Money movements that committed")
                .tag("type", type)
                .register(registry);
    }

    private Counter rejectedCounter(String type, String reason) {
        return Counter.builder("finpay.transactions.rejected")
                .description("Money movements refused by a business rule (audited as *_FAILED)")
                .tag("type", type)
                .tag("reason", reason)
                .register(registry);
    }

    private Counter lockoutCounter() {
        return Counter.builder("finpay.auth.lockouts")
                .description("Accounts temporarily locked after too many wrong passwords")
                .register(registry);
    }

    private Counter loginCounter(String outcome) {
        return Counter.builder("finpay.auth.login.attempts")
                .description("Login attempts by outcome")
                .tag("outcome", outcome)
                .register(registry);
    }

    private Counter reuseCounter() {
        return Counter.builder("finpay.auth.refresh_token.reuse_detected")
                .description("Already-used refresh tokens presented again (session revoked)")
                .register(registry);
    }

    private Counter refreshCounter(String outcome) {
        return Counter.builder("finpay.auth.refresh_token.rotations")
                .description("Refresh token rotations by outcome")
                .tag("outcome", outcome)
                .register(registry);
    }
}
