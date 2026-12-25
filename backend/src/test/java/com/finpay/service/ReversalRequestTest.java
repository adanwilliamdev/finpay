package com.finpay.service;

import com.finpay.dto.request.TransferRequest;
import com.finpay.dto.response.TransactionResponse;
import com.finpay.exception.ReversalNotAllowedException;
import com.finpay.repository.UserRepository;
import com.finpay.repository.WalletRepository;
import com.finpay.support.AbstractPostgresIntegrationTest;
import com.finpay.support.TestFixtures;
import com.finpay.support.TestFixtures.Account;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReversalRequestTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private WalletRepository walletRepository;

    private TestFixtures fixtures;

    @BeforeEach
    void setUp() {
        fixtures = new TestFixtures(userRepository, walletRepository);
    }

    private TransactionResponse send(Account from, Account to) throws Exception {
        TransferRequest request = new TransferRequest();
        request.setSourceWalletId(from.wallet().getId());
        request.setDestinationWalletId(to.wallet().getWalletNumber());
        request.setAmount(new BigDecimal("40.00"));
        return fixtures.callAs(from.user(), () -> transactionService.transfer(request, fixtures.request()));
    }

    @Test
    void theSenderAsksAndOnlyTheRecipientMovesTheMoneyBack() throws Exception {
        Account a = fixtures.createAccount("100.00");
        Account b = fixtures.createAccount("0.00");
        String id = send(a, b).getId();

        assertThatThrownBy(() -> fixtures.callAs(a.user(),
                () -> transactionService.reverseTransaction(id, fixtures.request())))
                .isInstanceOf(AccessDeniedException.class);

        fixtures.callAs(a.user(), () -> transactionService.requestReversal(id));
        assertThat(fixtures.balanceOf(b)).isEqualByComparingTo("40.00");
        assertThatThrownBy(() -> fixtures.callAs(a.user(),
                () -> transactionService.approveReversal(id, fixtures.request())))
                .isInstanceOf(AccessDeniedException.class);

        fixtures.callAs(b.user(), () -> transactionService.approveReversal(id, fixtures.request()));
        assertThat(fixtures.balanceOf(a)).isEqualByComparingTo("100.00");
        assertThat(fixtures.balanceOf(b)).isEqualByComparingTo("0.00");
    }

    @Test
    void aRefusedRequestIsFinal() throws Exception {
        Account a = fixtures.createAccount("100.00");
        Account b = fixtures.createAccount("0.00");
        String id = send(a, b).getId();
        fixtures.callAs(a.user(), () -> transactionService.requestReversal(id));

        fixtures.callAs(b.user(), () -> transactionService.rejectReversal(id));

        assertThatThrownBy(() -> fixtures.callAs(a.user(), () -> transactionService.requestReversal(id)))
                .isInstanceOf(ReversalNotAllowedException.class);
        assertThatThrownBy(() -> fixtures.callAs(b.user(),
                () -> transactionService.approveReversal(id, fixtures.request())))
                .isInstanceOf(ReversalNotAllowedException.class);
        assertThat(fixtures.balanceOf(b)).isEqualByComparingTo("40.00");
    }

    @Test
    void theRecipientDoesNotSeeTheSendersBalance() throws Exception {
        Account a = fixtures.createAccount("100.00");
        Account b = fixtures.createAccount("0.00");
        TransactionResponse sent = send(a, b);

        assertThat(sent.getBalanceBefore()).isEqualByComparingTo("100.00");
        TransactionResponse received = fixtures.callAs(b.user(), () -> transactionService
                .getBalanceSummary(b.wallet().getId()).getRecentTransactions().get(0));
        assertThat(received.getBalanceBefore()).isNull();
        assertThat(received.getBalanceAfter()).isNull();
    }
}
