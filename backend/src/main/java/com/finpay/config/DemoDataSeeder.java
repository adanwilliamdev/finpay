package com.finpay.config;

import com.finpay.entity.Currency;
import com.finpay.entity.Transaction;
import com.finpay.entity.User;
import com.finpay.entity.Wallet;
import com.finpay.repository.TransactionRepository;
import com.finpay.repository.UserRepository;
import com.finpay.repository.WalletRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.UUID;

/**
 * Creates the demo accounts advertised in the README (admin@finpay.com / user@finpay.com).
 * <p>
 * Deliberately a runtime seeder instead of a Flyway migration: a migration runs in EVERY
 * environment, so production would get an admin account with a publicly documented password.
 * This bean only exists when {@code finpay.seed.demo-users=true} (env var SEED_DEMO_USERS),
 * which is enabled by the {@code dev} profile and is off by default.
 * Idempotent: accounts that already exist are left untouched.
 * <p>
 * Passwords: the well-known defaults ({@code Admin@123} / {@code User@123}) are used ONLY when
 * the {@code dev} profile is active. Anywhere else the seeded accounts get the password from
 * {@code SEED_ADMIN_PASSWORD} / {@code SEED_USER_PASSWORD}, or - when those are blank - a random
 * one that is printed once in the log. A deployment that forgot to disable seeding therefore
 * never ends up with an admin whose password is published in the README.
 */
@Component
@ConditionalOnProperty(name = "finpay.seed.demo-users", havingValue = "true")
@Slf4j
public class DemoDataSeeder implements CommandLineRunner {

    private static final String ADMIN_EMAIL = "admin@finpay.com";
    private static final String DEV_ADMIN_PASSWORD = "Admin@123";
    private static final String USER_EMAIL = "user@finpay.com";
    private static final String DEV_USER_PASSWORD = "User@123";
    private static final BigDecimal USER_INITIAL_BALANCE = new BigDecimal("1000.00");

    private static final String PASSWORD_ALPHABET =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
    private static final String PASSWORD_SPECIALS = "@#$%&+=";
    private static final int GENERATED_PASSWORD_LENGTH = 20;

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final TransactionRepository transactionRepository;
    private final PasswordEncoder passwordEncoder;
    private final Environment environment;
    private final String configuredAdminPassword;
    private final String configuredUserPassword;
    private final SecureRandom random = new SecureRandom();

    public DemoDataSeeder(UserRepository userRepository,
                          WalletRepository walletRepository,
                          TransactionRepository transactionRepository,
                          PasswordEncoder passwordEncoder,
                          Environment environment,
                          @Value("${finpay.seed.admin-password:}") String configuredAdminPassword,
                          @Value("${finpay.seed.user-password:}") String configuredUserPassword) {
        this.userRepository = userRepository;
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.passwordEncoder = passwordEncoder;
        this.environment = environment;
        this.configuredAdminPassword = configuredAdminPassword;
        this.configuredUserPassword = configuredUserPassword;
    }

    @Override
    @Transactional
    public void run(String... args) {
        log.warn("Demo data seeding is ENABLED (finpay.seed.demo-users=true). Never enable it in production.");

        createUserIfMissing(ADMIN_EMAIL, configuredAdminPassword, DEV_ADMIN_PASSWORD, "FinPay Admin", "00000000191",
                User.UserRole.ADMIN, "WPADMIN01", BigDecimal.ZERO);
        createUserIfMissing(USER_EMAIL, configuredUserPassword, DEV_USER_PASSWORD, "Demo User", "52998224725",
                User.UserRole.USER, "WPUSER001", USER_INITIAL_BALANCE);
    }

    private void createUserIfMissing(String email, String configuredPassword, String devPassword, String fullName,
                                     String document, User.UserRole role, String walletNumber,
                                     BigDecimal initialBalance) {
        if (userRepository.existsByEmail(email) || userRepository.existsByDocumentNumber(document)) {
            log.info("Demo user {} already exists - skipping", email);
            return;
        }

        String rawPassword;
        boolean generated = false;
        if (StringUtils.hasText(configuredPassword)) {
            rawPassword = configuredPassword;
        } else if (environment.acceptsProfiles(Profiles.of("dev"))) {
            rawPassword = devPassword;
        } else {
            rawPassword = generatePassword();
            generated = true;
        }

        User user = userRepository.save(User.builder()
                .email(email)
                .password(passwordEncoder.encode(rawPassword))
                .fullName(fullName)
                .documentNumber(document)
                .role(role)
                .enabled(true)
                .accountNonLocked(true)
                .emailVerified(true)
                .build());

        Wallet wallet = walletRepository.save(Wallet.builder()
                .walletNumber(walletNumber)
                .balance(initialBalance)
                .currency(Currency.BRL)
                .status(Wallet.WalletStatus.ACTIVE)
                .user(user)
                .build());

        if (initialBalance.signum() > 0) {
            // Keep the ledger consistent with the wallet: the opening balance is a real deposit.
            transactionRepository.save(Transaction.builder()
                    .transactionId("TXN-SEED-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase())
                    .amount(initialBalance)
                    .type(Transaction.TransactionType.DEPOSIT)
                    .status(Transaction.TransactionStatus.COMPLETED)
                    .description("Demo opening balance")
                    .currency(Currency.BRL)
                    .destinationWallet(wallet)
                    .balanceBefore(BigDecimal.ZERO)
                    .balanceAfter(initialBalance)
                    .ipAddress("127.0.0.1")
                    .userAgent("demo-seeder")
                    .build());
        }

        log.info("Created demo user {} ({}), wallet {}", email, role, walletNumber);
        if (generated) {
            // Printed exactly once, at creation time; it is not stored anywhere in clear text.
            log.warn("DEMO CREDENTIALS (generated, shown only once)\n    login:    {}\n    password: {}",
                    email, rawPassword);
        }
    }

    /** Random password that also satisfies the registration password policy (upper, lower, digit, special). */
    private String generatePassword() {
        StringBuilder password = new StringBuilder(GENERATED_PASSWORD_LENGTH);
        for (int i = 0; i < GENERATED_PASSWORD_LENGTH - 4; i++) {
            password.append(PASSWORD_ALPHABET.charAt(random.nextInt(PASSWORD_ALPHABET.length())));
        }
        // One of each class guaranteed, then everything is shuffled together.
        password.append("ABCDEFGHJKLMNPQRSTUVWXYZ".charAt(random.nextInt(24)));
        password.append("abcdefghijkmnopqrstuvwxyz".charAt(random.nextInt(25)));
        password.append("23456789".charAt(random.nextInt(8)));
        password.append(PASSWORD_SPECIALS.charAt(random.nextInt(PASSWORD_SPECIALS.length())));
        for (int i = password.length() - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            char tmp = password.charAt(i);
            password.setCharAt(i, password.charAt(j));
            password.setCharAt(j, tmp);
        }
        return password.toString();
    }
}
