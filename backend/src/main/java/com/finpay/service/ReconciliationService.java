package com.finpay.service;

import com.finpay.observability.CorrelationId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Checks that every wallet's stored balance equals what its ledger says it should be, so that a
 * bug, a manual SQL fix or tampering that changes one side without the other is noticed in
 * hours instead of never.
 * <p>
 * The ledger rule is the one {@code getBalanceSummary} already shows to users, computed over the
 * COMPLETED rows only (REVERSED originals and FAILED attempts never moved money, and a REVERSAL
 * row is the mirror image of the original it cancels, which is itself excluded):
 * <pre>
 *   balance = deposits received + transfers received - withdrawals - transfers sent
 * </pre>
 * The comparison is ONE SQL statement, so it sees a single consistent snapshot of wallets and
 * transactions (money movements commit both together) and never reports a movement that is
 * half-visible.
 * <p>
 * Several backend replicas can run this job: a PostgreSQL advisory lock (transaction scoped, so
 * it is released even if the instance dies mid-run) lets only one of them do the work in each
 * cycle. No extra table or library is needed.
 * <p>
 * Cost: the check reads every COMPLETED transaction, which is fine for the volumes this project
 * targets; at much larger volumes, reconcile incrementally (per period / per touched wallet).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ReconciliationService {

    /** Arbitrary constant shared by all instances: "who runs the reconciliation this cycle". */
    static final long CLUSTER_LOCK_KEY = 7_201_001L;

    private static final String MISMATCH_SQL = """
            SELECT w.id, w.wallet_number,
                   w.balance AS actual_balance,
                   COALESCE(l.net, 0) AS ledger_balance
            FROM wallets w
            LEFT JOIN (
                SELECT wallet_id, SUM(delta) AS net
                FROM (
                    SELECT destination_wallet_id AS wallet_id, amount AS delta
                    FROM transactions
                    WHERE status = 'COMPLETED' AND type IN ('DEPOSIT', 'TRANSFER')
                      AND destination_wallet_id IS NOT NULL
                    UNION ALL
                    SELECT source_wallet_id AS wallet_id, -amount AS delta
                    FROM transactions
                    WHERE status = 'COMPLETED' AND type IN ('WITHDRAWAL', 'TRANSFER')
                      AND source_wallet_id IS NOT NULL
                ) movements
                GROUP BY wallet_id
            ) l ON l.wallet_id = w.id
            WHERE w.balance <> COALESCE(l.net, 0)
            ORDER BY w.wallet_number
            LIMIT ?
            """;

    private final JdbcTemplate jdbc;
    private final AuditService auditService;

    /** Caps one run's log/audit output if something corrupts many wallets at once. */
    @Value("${finpay.reconciliation.max-reported:100}")
    private int maxReported;

    /** A wallet whose stored balance disagrees with its ledger. */
    public record Mismatch(String walletId, String walletNumber,
                           BigDecimal actualBalance, BigDecimal ledgerBalance) {
        /** Positive: the wallet holds more than its ledger justifies. */
        public BigDecimal difference() {
            return actualBalance.subtract(ledgerBalance);
        }
    }

    /**
     * Scheduled entry point (cron in {@code finpay.reconciliation.cron}; {@code -} disables it).
     * Mismatches are logged at ERROR with a fixed marker (alert on it) and written to the audit
     * trail as {@code RECONCILIATION_MISMATCH}.
     */
    @Scheduled(cron = "${finpay.reconciliation.cron:0 15 * * * *}")
    @Transactional
    public void runScheduled() {
        // No HTTP request here, so the run gets its own correlation ID: its log lines and the
        // RECONCILIATION_MISMATCH audit entries it writes can be matched.
        MDC.put(CorrelationId.MDC_KEY, "job-reconciliation-" + CorrelationId.generate());
        try {
            if (!acquireClusterLock()) {
                log.debug("Ledger reconciliation skipped: another instance is running it");
                return;
            }
            report(findMismatches(maxReported));
        } finally {
            MDC.remove(CorrelationId.MDC_KEY);
        }
    }

    /** Wallets whose balance differs from the ledger, at most {@code limit} of them. */
    @Transactional(readOnly = true)
    public List<Mismatch> findMismatches(int limit) {
        return jdbc.query(MISMATCH_SQL,
                (rs, row) -> new Mismatch(rs.getString("id"), rs.getString("wallet_number"),
                        rs.getBigDecimal("actual_balance"), rs.getBigDecimal("ledger_balance")),
                limit);
    }

    private boolean acquireClusterLock() {
        Boolean acquired = jdbc.queryForObject("SELECT pg_try_advisory_xact_lock(?)", Boolean.class,
                CLUSTER_LOCK_KEY);
        return Boolean.TRUE.equals(acquired);
    }

    private void report(List<Mismatch> mismatches) {
        if (mismatches.isEmpty()) {
            log.info("Ledger reconciliation OK: every wallet balance matches its ledger");
            return;
        }
        for (Mismatch m : mismatches) {
            log.error("LEDGER RECONCILIATION MISMATCH wallet={} number={} balance={} ledger={} difference={}",
                    m.walletId(), m.walletNumber(), m.actualBalance().toPlainString(),
                    m.ledgerBalance().toPlainString(), m.difference().toPlainString());
            // old value = what the ledger justifies, new value = what the wallet actually holds.
            auditService.logAction("RECONCILIATION_MISMATCH", "Wallet", m.walletId(),
                    m.ledgerBalance().toPlainString(), m.actualBalance().toPlainString(),
                    "Wallet balance does not match its ledger");
        }
        if (mismatches.size() >= maxReported) {
            log.error("LEDGER RECONCILIATION MISMATCH list truncated at {} wallets; there may be more",
                    maxReported);
        }
    }
}
