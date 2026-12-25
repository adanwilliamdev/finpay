package com.finpay.service;

import com.finpay.entity.AccountToken;
import com.finpay.entity.User;
import com.finpay.repository.AccountTokenRepository;
import com.finpay.repository.UserRepository;
import com.finpay.security.RefreshTokenService;
import com.finpay.security.SecurityUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

/** E-mail verification and password recovery/change. */
@Service
@RequiredArgsConstructor
public class AccountService {

    private static final Duration COOLDOWN = Duration.ofMinutes(1);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AccountTokenRepository tokens;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokens;
    private final AuditService auditService;
    private final Mailer mailer;
    private final Clock clock;

    @Value("${finpay.mail.app-url:http://localhost:3000}")
    private String appUrl;

    @Transactional
    public void sendVerification(User user) {
        issue(user, AccountToken.Type.VERIFY_EMAIL, Duration.ofHours(24),
                "Confirme seu e-mail no FinPay", "/verify-email");
    }

    @Transactional
    public void resendVerification() {
        User user = users.findById(SecurityUtil.getCurrentUserId()).orElseThrow();
        if (!user.isEmailVerified()) {
            sendVerification(user);
        }
    }

    /** Silent for unknown addresses: the answer must not say who has an account. */
    @Transactional
    public void forgotPassword(String email) {
        users.findByEmail(email.trim().toLowerCase(Locale.ROOT))
                .filter(User::isEnabled)
                .ifPresent(user -> issue(user, AccountToken.Type.RESET_PASSWORD, Duration.ofMinutes(30),
                        "Redefinição de senha do FinPay", "/reset-password"));
    }

    @Transactional
    public void verifyEmail(String rawToken) {
        User user = consume(rawToken, AccountToken.Type.VERIFY_EMAIL);
        user.setEmailVerified(true);
        users.save(user);
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        User user = consume(rawToken, AccountToken.Type.RESET_PASSWORD);
        // Using the link proves control of the mailbox.
        user.setEmailVerified(true);
        user.setFailedLoginAttempts(0);
        user.setLockoutUntil(null);
        setPassword(user, newPassword, "PASSWORD_RESET");
    }

    /** Ends every session; the caller then opens a new one for the current browser. */
    @Transactional
    public User changePassword(String currentPassword, String newPassword) {
        User user = users.findById(SecurityUtil.getCurrentUserId()).orElseThrow();
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new IllegalArgumentException("Senha atual incorreta");
        }
        setPassword(user, newPassword, "PASSWORD_CHANGED");
        return user;
    }

    private void setPassword(User user, String password, String action) {
        user.setPassword(passwordEncoder.encode(password));
        users.save(user);
        tokens.deleteByUserIdAndType(user.getId(), AccountToken.Type.RESET_PASSWORD);
        refreshTokens.revokeAllForUser(user.getId());
        auditService.logAction(action, "User", user.getId(), null, null, "Password updated");
    }

    private void issue(User user, AccountToken.Type type, Duration ttl, String subject, String path) {
        Instant now = Instant.now(clock);
        if (tokens.existsByUserIdAndTypeAndCreatedAtAfter(user.getId(), type, now.minus(COOLDOWN))) {
            return;
        }
        tokens.deleteByUserIdAndType(user.getId(), type);
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.save(AccountToken.builder()
                .userId(user.getId())
                .type(type)
                .tokenHash(hash(raw))
                .expiresAt(now.plus(ttl))
                .build());
        // The token travels in the fragment, which browsers never send to servers or proxies.
        mailer.send(user.getEmail(), subject, appUrl + path + "#" + raw);
    }

    private User consume(String rawToken, AccountToken.Type type) {
        Instant now = Instant.now(clock);
        AccountToken token = tokens.findByTokenHash(hash(rawToken))
                .filter(t -> t.getType() == type && t.getUsedAt() == null && t.getExpiresAt().isAfter(now))
                .orElseThrow(() -> new IllegalArgumentException("Link inválido ou expirado"));
        token.setUsedAt(now);
        tokens.save(token);
        return users.findById(token.getUserId()).orElseThrow();
    }

    static String hash(String raw) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
