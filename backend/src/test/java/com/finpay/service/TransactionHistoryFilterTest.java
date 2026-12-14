package com.finpay.service;

import com.finpay.dto.request.DepositRequest;
import com.finpay.dto.request.TransactionFilter;
import com.finpay.dto.request.TransferRequest;
import com.finpay.dto.request.WithdrawRequest;
import com.finpay.dto.response.TransactionResponse;
import com.finpay.entity.Transaction.TransactionStatus;
import com.finpay.entity.Transaction.TransactionType;
import com.finpay.exception.InsufficientBalanceException;
import com.finpay.repository.TransactionRepository;
import com.finpay.repository.UserRepository;
import com.finpay.repository.WalletRepository;
import com.finpay.support.AbstractPostgresIntegrationTest;
import com.finpay.support.TestFixtures;
import com.finpay.support.TestFixtures.Account;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Wallet history filters (type, status, period, text search), run against a real PostgreSQL.
 * Not @Transactional on purpose: the service commits on its own, like in production.
 */
class TransactionHistoryFilterTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private TransactionService transactionService;
    @Autowired
    private TransactionRepository transactionRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private WalletRepository walletRepository;

    private TestFixtures fixtures;

    @BeforeEach
    void setUp() {
        fixtures = new TestFixtures(userRepository, walletRepository);
    }

    private Page<TransactionResponse> history(Account owner, TransactionFilter filter) throws Exception {
        return fixtures.callAs(owner.user(), () -> transactionService.getTransactionsByWallet(
                owner.wallet().getId(), filter, PageRequest.of(0, 50)));
    }

    private TransactionResponse deposit(Account admin, Account to, String amount, String description) throws Exception {
        return fixtures.callAs(admin.user(), () -> transactionService.deposit(DepositRequest.builder()
                .walletId(to.wallet().getId())
                .amount(new BigDecimal(amount))
                .description(description)
                .build(), fixtures.request()));
    }

    private TransactionResponse withdraw(Account from, String amount, String description) throws Exception {
        return fixtures.callAs(from.user(), () -> transactionService.withdraw(WithdrawRequest.builder()
                .walletId(from.wallet().getId())
                .amount(new BigDecimal(amount))
                .description(description)
                .build(), fixtures.request()));
    }

    private TransactionResponse transfer(Account from, Account to, String amount, String description) throws Exception {
        return fixtures.callAs(from.user(), () -> transactionService.transfer(TransferRequest.builder()
                .sourceWalletId(from.wallet().getId())
                .destinationWalletId(to.wallet().getWalletNumber())
                .amount(new BigDecimal(amount))
                .description(description)
                .build(), fixtures.request()));
    }

    @Test
    void filtersByTypeStatusAndText() throws Exception {
        Account admin = fixtures.createAdmin();
        Account alice = fixtures.createAccount("0.00");
        Account bob = fixtures.createAccount("0.00");

        deposit(admin, alice, "500.00", "salary december");
        withdraw(alice, "20.00", "coffee beans");
        transfer(alice, bob, "100.00", "rent 100%_share");
        // Rejected for lack of funds: recorded as FAILED on the sender's side only.
        assertThatThrownBy(() -> transfer(alice, bob, "9999.00", "too much"))
                .isInstanceOf(InsufficientBalanceException.class);

        assertThat(history(alice, TransactionFilter.none()).getTotalElements()).isEqualTo(4);

        assertThat(history(alice, new TransactionFilter(TransactionType.DEPOSIT, null, null, null, null))
                .getContent()).extracting(TransactionResponse::getDescription).containsExactly("salary december");

        // The ledger prefixes the reason to the original description of a rejected attempt.
        assertThat(history(alice, new TransactionFilter(null, TransactionStatus.FAILED, null, null, null))
                .getContent()).extracting(TransactionResponse::getDescription)
                .singleElement().asString().contains("Insufficient balance").endsWith("too much");

        // Case-insensitive "contains" on the description...
        assertThat(history(alice, new TransactionFilter(null, null, null, null, "COFFEE"))
                .getContent()).extracting(TransactionResponse::getDescription).containsExactly("coffee beans");

        // ...and % / _ are literal characters, not wildcards.
        assertThat(history(alice, new TransactionFilter(null, null, null, null, "100%_share"))
                .getContent()).hasSize(1);
        assertThat(history(alice, new TransactionFilter(null, null, null, null, "%"))
                .getContent()).hasSize(1);
    }

    @Test
    void recipientNeverSeesFailedAttemptsEvenWhenFiltering() throws Exception {
        Account admin = fixtures.createAdmin();
        Account alice = fixtures.createAccount("0.00");
        Account bob = fixtures.createAccount("0.00");

        deposit(admin, alice, "50.00", "seed");
        assertThatThrownBy(() -> transfer(alice, bob, "9999.00", "never happened"))
                .isInstanceOf(InsufficientBalanceException.class);

        assertThat(history(bob, TransactionFilter.none()).getTotalElements()).isZero();
        assertThat(history(bob, new TransactionFilter(null, TransactionStatus.FAILED, null, null, null))
                .getTotalElements()).isZero();
        assertThat(history(bob, new TransactionFilter(null, null, null, null, "never happened"))
                .getTotalElements()).isZero();
    }

    @Test
    void periodIsInclusiveOnFromAndExclusiveOnTo() throws Exception {
        Account admin = fixtures.createAdmin();
        Account alice = fixtures.createAccount("0.00");

        TransactionResponse created = deposit(admin, alice, "10.00", "period test");
        // Use what PostgreSQL stored (microseconds), not the in-memory nanosecond value.
        Instant at = transactionRepository.findById(created.getId()).orElseThrow().getCreatedAt();

        assertThat(history(alice, new TransactionFilter(null, null, at, at.plusSeconds(1), null))
                .getTotalElements()).isEqualTo(1);              // from is inclusive
        assertThat(history(alice, new TransactionFilter(null, null, at.minusSeconds(60), at, null))
                .getTotalElements()).isZero();                  // to is exclusive
        assertThat(history(alice, new TransactionFilter(null, null, at.plus(1, ChronoUnit.DAYS), null, null))
                .getTotalElements()).isZero();
    }

    @Test
    void historyIsNewestFirstAndStillProtectedByOwnership() throws Exception {
        Account admin = fixtures.createAdmin();
        Account alice = fixtures.createAccount("0.00");
        Account mallory = fixtures.createAccount("0.00");

        deposit(admin, alice, "10.00", "first");
        deposit(admin, alice, "20.00", "second");

        List<String> order = history(alice, TransactionFilter.none()).getContent().stream()
                .map(TransactionResponse::getDescription).toList();
        assertThat(order).containsExactly("second", "first");

        assertThatThrownBy(() -> fixtures.callAs(mallory.user(), () -> transactionService.getTransactionsByWallet(
                alice.wallet().getId(), TransactionFilter.none(), PageRequest.of(0, 10))))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void invalidFilterCombinationsAreRejected() {
        Instant now = Instant.now();
        assertThatThrownBy(() -> new TransactionFilter(null, null, now, now, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TransactionFilter(null, null, null, null, "x".repeat(101)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new TransactionFilter(null, null, null, null, "   ").search()).isNull();
    }
}
