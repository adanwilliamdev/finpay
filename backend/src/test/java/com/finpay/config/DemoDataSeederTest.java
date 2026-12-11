package com.finpay.config;

import com.finpay.repository.TransactionRepository;
import com.finpay.repository.UserRepository;
import com.finpay.repository.WalletRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Pure unit tests (no Spring context, no Docker). */
class DemoDataSeederTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final WalletRepository walletRepository = mock(WalletRepository.class);
    private final TransactionRepository transactionRepository = mock(TransactionRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);

    DemoDataSeederTest() {
        when(userRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(walletRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(passwordEncoder.encode(anyString())).thenAnswer(invocation -> "enc:" + invocation.getArgument(0));
    }

    private DemoDataSeeder seeder(MockEnvironment environment, String adminPassword, String userPassword) {
        return new DemoDataSeeder(userRepository, walletRepository, transactionRepository, passwordEncoder,
                environment, adminPassword, userPassword);
    }

    private List<String> encodedPasswords() {
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(passwordEncoder, times(2)).encode(captor.capture());
        return captor.getAllValues();
    }

    @Test
    void devProfileUsesTheDocumentedDefaults() {
        MockEnvironment dev = new MockEnvironment();
        dev.setActiveProfiles("dev");

        seeder(dev, "", "").run();

        assertThat(encodedPasswords()).containsExactly("Admin@123", "User@123");
    }

    @Test
    void anyOtherProfileNeverGetsTheDocumentedDefaults() {
        seeder(new MockEnvironment(), "", "").run();

        List<String> passwords = encodedPasswords();
        assertThat(passwords).doesNotContain("Admin@123", "User@123");
        assertThat(passwords.get(0)).isNotEqualTo(passwords.get(1));
        for (String password : passwords) {
            assertThat(password).hasSize(20)
                    .matches(".*[A-Z].*").matches(".*[a-z].*").matches(".*[0-9].*").matches(".*[@#$%&+=].*");
        }
    }

    @Test
    void explicitlyConfiguredPasswordsAlwaysWin() {
        MockEnvironment dev = new MockEnvironment();
        dev.setActiveProfiles("dev");

        seeder(dev, "Chosen-Admin-1", "Chosen-User-1").run();

        assertThat(encodedPasswords()).containsExactly("Chosen-Admin-1", "Chosen-User-1");
    }
}
