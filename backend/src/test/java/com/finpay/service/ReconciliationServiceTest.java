package com.finpay.service;

import com.finpay.dto.request.DepositRequest;
import com.finpay.dto.request.TransferRequest;
import com.finpay.dto.request.WithdrawRequest;
import com.finpay.dto.response.TransactionResponse;
import com.finpay.exception.InsufficientBalanceException;
import com.finpay.repository.UserRepository;
import com.finpay.repository.WalletRepository;
import com.finpay.service.ReconciliationService.Mismatch;
import com.finpay.support.AbstractPostgresIntegrationTest;
import com.finpay.support.ConcurrencyHelper;
import com.finpay.support.TestFixtures;
import com.finpay.support.TestFixtures.Account;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The ledger/balance reconciliation on real PostgreSQL. The database is shared with every other
 * integration test, and their fixtures create wallets with a balance but no ledger rows, so
 * the assertions look at the wallets created HERE, never at "no mismatch at all".
 */
@TestPropertySource(properties = "finpay.reconciliation.max-reported=100000")
class ReconciliationServiceTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private ReconciliationService reconciliation;
    @Autowired
    private TransactionService transactionService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private WalletRepository walletRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private TransactionTemplate transactionTemplate;

    private TestFixtures fixtures;

    @BeforeEach
    void setUp() {
        fixtures = new TestFixtures(userRepository, walletRepository);
    }

    private List<Mismatch> mismatches() {
        return reconciliation.findMismatches(Integer.MAX_VALUE);
    }

    private List<String> mismatchedWalletIds() {
        return mismatches().stream().map(Mismatch::walletId).toList();
    }

    private long mismatchAuditRows() {
        return jdbc.queryForObject(
                "SELECT count(*) FROM audit_logs WHERE action = 'RECONCILIATION_MISMATCH'", Long.class);
    }

    private TransactionResponse deposit(Account admin, Account to, String amount) throws Exception {
        return fixtures.callAs(admin.user(), () -> transactionService.deposit(DepositRequest.builder()
                .walletId(to.wallet().getId()).amount(new BigDecimal(amount)).build(), fixtures.request()));
    }

    private TransactionResponse withdraw(Account from, String amount) throws Exception {
        return fixtures.callAs(from.user(), () -> transactionService.withdraw(WithdrawRequest.builder()
                .walletId(from.wallet().getId()).amount(new BigDecimal(amount)).build(), fixtures.request()));
    }

    private TransferRequest transferRequest(Account from, Account to, String amount) {
        return TransferRequest.builder()
                .sourceWalletId(from.wallet().getId())
                .destinationWalletId(to.wallet().getWalletNumber())
                .amount(new BigDecimal(amount))
                .build();
    }

    private TransactionResponse transfer(Account from, Account to, String amount) throws Exception {
        return fixtures.callAs(from.user(),
                () -> transactionService.transfer(transferRequest(from, to, amount), fixtures.request()));
    }

    @Test
    void balancesBuiltThroughTheServiceAlwaysMatchTheLedger() throws Exception {
        Account admin = fixtures.createAdmin();
        Account alice = fixtures.createAccount("0.00");
        Account bob = fixtures.createAccount("0.00");

        deposit(admin, alice, "500.00");
        transfer(alice, bob, "120.00");
        withdraw(bob, "20.00");

        // Reversals: a transfer (by its sender) and a deposit (by an admin).
        TransactionResponse transferToUndo = transfer(alice, bob, "30.00");
        fixtures.callAs(alice.user(),
                () -> transactionService.reverseTransaction(transferToUndo.getId(), fixtures.request()));
        TransactionResponse depositToUndo = deposit(admin, bob, "5.00");
        fixtures.callAs(admin.user(),
                () -> transactionService.reverseTransaction(depositToUndo.getId(), fixtures.request()));

        // A rejected attempt must not disturb anything.
        assertThatThrownBy(() -> transfer(alice, bob, "99999.00")).isInstanceOf(InsufficientBalanceException.class);

        assertThat(fixtures.balanceOf(alice)).isEqualByComparingTo("380.00");
        assertThat(fixtures.balanceOf(bob)).isEqualByComparingTo("100.00");
        assertThat(mismatchedWalletIds()).doesNotContain(alice.wallet().getId(), bob.wallet().getId());
    }

    @Test
    void aBalanceThatWasChangedOutsideTheLedgerIsReported() throws Exception {
        Account admin = fixtures.createAdmin();
        Account alice = fixtures.createAccount("0.00");
        deposit(admin, alice, "50.00");
        assertThat(mismatchedWalletIds()).doesNotContain(alice.wallet().getId());

        // A "manual fix" that touches the wallet but not the ledger.
        jdbc.update("UPDATE wallets SET balance = balance + 1.00 WHERE id = ?", alice.wallet().getId());

        Mismatch found = mismatches().stream()
                .filter(m -> m.walletId().equals(alice.wallet().getId())).findFirst().orElseThrow();
        assertThat(found.ledgerBalance()).isEqualByComparingTo("50.00");
        assertThat(found.actualBalance()).isEqualByComparingTo("51.00");
        assertThat(found.difference()).isEqualByComparingTo("1.00");
    }

    @Test
    void aBalanceWithNoLedgerAtAllIsReportedAgainstZero() {
        Account unbacked = fixtures.createAccount("100.00");

        Mismatch found = mismatches().stream()
                .filter(m -> m.walletId().equals(unbacked.wallet().getId())).findFirst().orElseThrow();
        assertThat(found.ledgerBalance()).isEqualByComparingTo("0");
        assertThat(found.difference()).isEqualByComparingTo("100.00");
    }

    @Test
    void theScheduledRunWritesEachMismatchToTheAuditTrail() {
        Account unbacked = fixtures.createAccount("42.00");

        reconciliation.runScheduled();

        Long rows = jdbc.queryForObject(
                "SELECT count(*) FROM audit_logs WHERE action = 'RECONCILIATION_MISMATCH' AND entity_id = ?",
                Long.class, unbacked.wallet().getId());
        assertThat(rows).isEqualTo(1);
    }

    @Test
    void anInstanceThatCannotTakeTheClusterLockDoesNothing() throws Exception {
        fixtures.createAccount("100.00"); // guarantees there is something to report
        long before = mismatchAuditRows();

        ExecutorService otherInstance = Executors.newSingleThreadExecutor();
        try {
            // This transaction plays "another replica that is already reconciling".
            transactionTemplate.executeWithoutResult(status -> {
                jdbc.execute("SELECT pg_advisory_xact_lock(" + ReconciliationService.CLUSTER_LOCK_KEY + ")");
                try {
                    otherInstance.submit(reconciliation::runScheduled).get(30, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
        } finally {
            otherInstance.shutdownNow();
        }

        assertThat(mismatchAuditRows()).isEqualTo(before);
    }

    @Test
    void balancesStillMatchTheLedgerAfterConcurrentTransfersAndOverdraftAttempts() throws Exception {
        Account admin = fixtures.createAdmin();
        Account alice = fixtures.createAccount("0.00");
        Account bob = fixtures.createAccount("0.00");
        deposit(admin, alice, "1000.00");
        deposit(admin, bob, "20.00");

        List<Callable<TransactionResponse>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            tasks.add(() -> fixtures.callAs(alice.user(),
                    () -> transactionService.transfer(transferRequest(alice, bob, "10.00"), fixtures.request())));
        }
        // Bob sends more than he can ever hold at once, so some of these are rejected.
        for (int i = 0; i < 10; i++) {
            tasks.add(() -> fixtures.callAs(bob.user(),
                    () -> transactionService.transfer(transferRequest(bob, alice, "15.00"), fixtures.request())));
        }

        List<ConcurrencyHelper.Result<TransactionResponse>> results = ConcurrencyHelper.runConcurrently(tasks);

        assertThat(results).anyMatch(ConcurrencyHelper.Result::succeeded);
        assertThat(fixtures.balanceOf(alice).add(fixtures.balanceOf(bob))).isEqualByComparingTo("1020.00");
        assertThat(mismatchedWalletIds()).doesNotContain(alice.wallet().getId(), bob.wallet().getId());
    }
}
