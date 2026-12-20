package com.finpay.service;

import com.finpay.dto.response.WalletResponse;
import com.finpay.entity.Wallet;
import com.finpay.repository.UserRepository;
import com.finpay.repository.WalletRepository;
import com.finpay.support.AbstractPostgresIntegrationTest;
import com.finpay.support.TestFixtures;
import com.finpay.support.TestFixtures.Account;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Wallet lifecycle, the paged admin listing and the currency CHECK constraint, on real PostgreSQL. */
class WalletAdminTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private WalletService walletService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private WalletRepository walletRepository;
    @Autowired
    private JdbcTemplate jdbc;

    private TestFixtures fixtures;

    @BeforeEach
    void setUp() {
        fixtures = new TestFixtures(userRepository, walletRepository);
    }

    @Test
    void blockThenActivateRoundTrip() {
        Account account = fixtures.createAccount("10.00");

        assertThat(walletService.blockWallet(account.wallet().getId()).getStatus()).isEqualTo("BLOCKED");
        assertThat(walletService.activateWallet(account.wallet().getId()).getStatus()).isEqualTo("ACTIVE");
    }

    @Test
    void closedWalletStaysClosed() {
        Account account = fixtures.createAccount("10.00");
        String id = account.wallet().getId();
        jdbc.update("UPDATE wallets SET status = 'CLOSED' WHERE id = ?", id);

        assertThatThrownBy(() -> walletService.blockWallet(id)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> walletService.activateWallet(id)).isInstanceOf(IllegalStateException.class);
        assertThat(walletRepository.findById(id).orElseThrow().getStatus()).isEqualTo(Wallet.WalletStatus.CLOSED);
    }

    @Test
    void walletListingIsPagedNewestFirst() {
        fixtures.createAccount("1.00");
        fixtures.createAccount("2.00");
        fixtures.createAccount("3.00");

        Page<WalletResponse> first = walletService.getAllWallets(PageRequest.of(0, 2));

        assertThat(first.getContent()).hasSize(2);
        assertThat(first.getTotalElements()).isGreaterThanOrEqualTo(3);
        assertThat(first.hasNext()).isTrue();
        assertThat(first.getContent().get(0).getCreatedAt())
                .isAfterOrEqualTo(first.getContent().get(1).getCreatedAt());
        // The owner's name is part of the response (fetched together with the page).
        assertThat(first.getContent()).allSatisfy(w -> assertThat(w.getUserFullName()).isNotBlank());
    }

    @Test
    void databaseRejectsAnUnsupportedCurrency() {
        Account account = fixtures.createAccount("10.00");

        assertThatThrownBy(() -> jdbc.update("UPDATE wallets SET currency = 'USD' WHERE id = ?",
                account.wallet().getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
