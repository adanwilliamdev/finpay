package com.finpay.observability;

import com.finpay.exception.CurrencyMismatchException;
import com.finpay.exception.InsufficientBalanceException;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** Pure unit tests (no Spring context, no Docker). */
class FinpayMetricsTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final FinpayMetrics metrics = new FinpayMetrics(registry);

    private double rejected(String type, String reason) {
        return registry.get("finpay.transactions.rejected").tags("type", type, "reason", reason).counter().count();
    }

    @Test
    void everySeriesExistsFromStartupAtZero() {
        // increase() in Prometheus cannot see the first increment of a series that did not exist yet.
        assertThat(rejected("TRANSFER", FinpayMetrics.REASON_INSUFFICIENT_BALANCE)).isEqualTo(0.0);
        assertThat(rejected("REVERSAL", FinpayMetrics.REASON_REVERSAL_NOT_ALLOWED)).isEqualTo(0.0);
        assertThat(registry.get("finpay.transactions.completed").tag("type", "DEPOSIT").counter().count()).isEqualTo(0.0);
        assertThat(registry.get("finpay.auth.lockouts").counter().count()).isEqualTo(0.0);
        assertThat(registry.get("finpay.auth.refresh_token.reuse_detected").counter().count()).isEqualTo(0.0);
        assertThat(registry.get("finpay.auth.login.attempts").tag("outcome", "bad_credentials").counter().count())
                .isEqualTo(0.0);
    }

    @Test
    void rejectionsAreCountedPerTypeAndReason() {
        metrics.transactionRejected("TRANSFER", FinpayMetrics.REASON_INSUFFICIENT_BALANCE);
        metrics.transactionRejected("TRANSFER", FinpayMetrics.REASON_INSUFFICIENT_BALANCE);
        metrics.transactionRejected("WITHDRAWAL", FinpayMetrics.REASON_WALLET_INACTIVE);

        assertThat(rejected("TRANSFER", FinpayMetrics.REASON_INSUFFICIENT_BALANCE)).isEqualTo(2.0);
        assertThat(rejected("WITHDRAWAL", FinpayMetrics.REASON_WALLET_INACTIVE)).isEqualTo(1.0);
        assertThat(rejected("TRANSFER", FinpayMetrics.REASON_WALLET_INACTIVE)).isEqualTo(0.0);
    }

    @Test
    void theRejectionReasonComesFromTheExceptionThatCausedIt() {
        assertThat(FinpayMetrics.rejectionReason(new InsufficientBalanceException("Insufficient balance")))
                .isEqualTo("insufficient_balance");
        assertThat(FinpayMetrics.rejectionReason(new CurrencyMismatchException("BRL -> USD")))
                .isEqualTo("currency_mismatch");
        assertThat(FinpayMetrics.rejectionReason(new IllegalStateException("Source wallet is not active")))
                .isEqualTo("wallet_inactive");
        assertThat(FinpayMetrics.rejectionReason(new IllegalArgumentException("anything else")))
                .isEqualTo("other");
    }

    @Test
    void theMoneyTimerRecordsDurationsPerTypeAndOutcome() {
        Timer.Sample sample = metrics.startTimer();
        metrics.stopMoneyTimer(sample, "TRANSFER", FinpayMetrics.OUTCOME_COMPLETED);

        Timer timer = registry.get("finpay.money.movement.duration")
                .tags("type", "TRANSFER", "outcome", "completed").timer();
        assertThat(timer.count()).isEqualTo(1);
    }

    /**
     * The alert rules reference metrics by their Prometheus names. This pins them to what the
     * application really exports, so renaming a metric cannot silently break an alert.
     */
    @Test
    void everyMetricUsedByTheAlertRulesIsExported() throws Exception {
        PrometheusMeterRegistry prometheus = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
        FinpayMetrics exported = new FinpayMetrics(prometheus);
        // Timers only appear in the scrape after their first observation.
        exported.stopMoneyTimer(exported.startTimer(), "TRANSFER", FinpayMetrics.OUTCOME_COMPLETED);
        String scrape = prometheus.scrape();

        // Tests run with backend/ as the working directory.
        String rules = Files.readString(Path.of("..", "monitoring", "alerts", "finpay-alerts.yml"));
        Set<String> used = new HashSet<>();
        Matcher matcher = Pattern.compile("finpay_[a-z_]+").matcher(rules);
        while (matcher.find()) {
            used.add(matcher.group());
        }

        assertThat(used).isNotEmpty();
        for (String metric : used) {
            assertThat(scrape).as("metric %s referenced by the alert rules", metric).contains(metric);
        }
    }
}
