package com.finpay.service;

import com.finpay.dto.request.TransferRequest;
import com.finpay.entity.Notification;
import com.finpay.entity.User;
import com.finpay.entity.WalletKey;
import com.finpay.repository.UserRepository;
import com.finpay.repository.WalletRepository;
import com.finpay.support.AbstractPostgresIntegrationTest;
import com.finpay.support.TestFixtures;
import com.finpay.support.TestFixtures.Account;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

class AccountAndKeysTest extends AbstractPostgresIntegrationTest {

    @MockitoBean
    private Mailer mailer;

    @Autowired
    private AccountService accountService;
    @Autowired
    private WalletKeyService walletKeyService;
    @Autowired
    private WalletService walletService;
    @Autowired
    private TransactionService transactionService;
    @Autowired
    private NotificationService notificationService;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private WalletRepository walletRepository;

    private TestFixtures fixtures;

    @BeforeEach
    void setUp() {
        fixtures = new TestFixtures(userRepository, walletRepository);
    }

    private String sentToken(User user) {
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(mailer).send(eq(user.getEmail()), anyString(), text.capture());
        return text.getValue().substring(text.getValue().indexOf('#') + 1);
    }

    private User reload(User user) {
        return userRepository.findById(user.getId()).orElseThrow();
    }

    @Test
    void aResetLinkWorksOnlyOnce() {
        User user = fixtures.createAccount("0.00").user();
        accountService.forgotPassword(user.getEmail());
        String token = sentToken(user);

        accountService.resetPassword(token, "Nova@1234");

        assertThat(passwordEncoder.matches("Nova@1234", reload(user).getPassword())).isTrue();
        assertThatThrownBy(() -> accountService.resetPassword(token, "Outra@1234"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void verificationMarksTheAccountAndEnablesTheEmailKey() throws Exception {
        Account a = fixtures.createAccount("0.00");
        assertThatThrownBy(() -> fixtures.callAs(a.user(), () -> walletKeyService.create(WalletKey.Type.EMAIL)))
                .isInstanceOf(IllegalStateException.class);

        accountService.sendVerification(a.user());
        accountService.verifyEmail(sentToken(a.user()));

        WalletKey key = fixtures.callAs(a.user(), () -> walletKeyService.create(WalletKey.Type.EMAIL));
        assertThat(walletKeyService.resolveWalletId(key.getValue().toUpperCase())).contains(a.wallet().getId());
        assertThat(walletService.lookupRecipient(key.getValue()).walletNumber())
                .isEqualTo(a.wallet().getWalletNumber());
        assertThat(fixtures.callAs(a.user(), walletKeyService::list)).hasSize(1);
        fixtures.callAs(a.user(), () -> {
            walletKeyService.delete(key.getId());
            return null;
        });
        assertThat(walletKeyService.resolveWalletId(key.getValue())).isEmpty();
    }

    @Test
    void changingThePasswordNeedsTheCurrentOne() throws Exception {
        User user = fixtures.createAccount("0.00").user();
        user.setPassword(passwordEncoder.encode("Antiga@123"));
        User saved = userRepository.save(user);

        assertThatThrownBy(() -> fixtures.callAs(saved, () -> accountService.changePassword("errada", "Nova@1234")))
                .isInstanceOf(IllegalArgumentException.class);
        fixtures.callAs(saved, () -> accountService.changePassword("Antiga@123", "Nova@1234"));
        assertThat(passwordEncoder.matches("Nova@1234", reload(saved).getPassword())).isTrue();
    }

    @Test
    void aTransferByRandomKeyNotifiesTheRecipient() throws Exception {
        Account a = fixtures.createAccount("100.00");
        Account b = fixtures.createAccount("0.00");
        WalletKey key = fixtures.callAs(b.user(), () -> walletKeyService.create(WalletKey.Type.RANDOM));

        TransferRequest request = new TransferRequest();
        request.setSourceWalletId(a.wallet().getId());
        request.setDestinationWalletId(key.getValue());
        request.setAmount(new BigDecimal("10.00"));
        fixtures.callAs(a.user(), () -> transactionService.transfer(request, fixtures.request()));

        NotificationService.Inbox inbox = fixtures.callAs(b.user(), notificationService::inbox);
        assertThat(inbox.unread()).isEqualTo(1);
        assertThat(inbox.items().get(0).getType()).isEqualTo(Notification.Type.TRANSFER_RECEIVED);
        fixtures.callAs(b.user(), () -> {
            notificationService.markAllRead();
            return null;
        });
        assertThat(fixtures.callAs(b.user(), notificationService::inbox).unread()).isZero();
        assertThat(fixtures.callAs(a.user(), transactionService::transferLimits).used())
                .isEqualByComparingTo("10.00");
    }
}
