package com.finpay.service;

import com.finpay.dto.request.DepositRequest;
import com.finpay.repository.UserRepository;
import com.finpay.repository.WalletRepository;
import com.finpay.support.AbstractPostgresIntegrationTest;
import com.finpay.support.TestFixtures;
import com.finpay.support.TestFixtures.Account;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The default configuration (finpay.deposit.self-service-enabled=false, which the test profile
 * overrides for the other tests): only an administrator can credit a wallet.
 */
@TestPropertySource(properties = "finpay.deposit.self-service-enabled=false")
class DepositAuthorizationTest extends AbstractPostgresIntegrationTest {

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

    private DepositRequest deposit(Account target, String amount) {
        return DepositRequest.builder().walletId(target.wallet().getId()).amount(new BigDecimal(amount)).build();
    }

    @Test
    void ordinaryUserCannotDepositIntoTheirOwnWallet() throws Exception {
        Account user = fixtures.createAccount("0.00");

        assertThatThrownBy(() -> fixtures.callAs(user.user(),
                () -> transactionService.deposit(deposit(user, "500.00"), fixtures.request())))
                .isInstanceOf(AccessDeniedException.class);

        assertThat(fixtures.balanceOf(user)).isEqualByComparingTo("0.00");
    }

    @Test
    void adminCanDepositIntoAnyWallet() throws Exception {
        Account user = fixtures.createAccount("0.00");
        Account admin = fixtures.createAdmin();

        fixtures.callAs(admin.user(),
                () -> transactionService.deposit(deposit(user, "500.00"), fixtures.request()));

        assertThat(fixtures.balanceOf(user)).isEqualByComparingTo("500.00");
    }
}
