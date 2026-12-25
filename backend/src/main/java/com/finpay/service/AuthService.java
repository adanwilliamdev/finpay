package com.finpay.service;

import com.finpay.dto.request.LoginRequest;
import com.finpay.dto.request.RegisterRequest;
import com.finpay.dto.response.AuthResponse;
import com.finpay.entity.Currency;
import com.finpay.entity.User;
import com.finpay.entity.Wallet;
import com.finpay.exception.AccountTemporarilyLockedException;
import com.finpay.exception.InvalidRefreshTokenException;
import com.finpay.exception.UserNotFoundException;
import com.finpay.observability.FinpayMetrics;
import com.finpay.repository.UserRepository;
import com.finpay.repository.WalletRepository;
import com.finpay.security.JwtTokenProvider;
import com.finpay.security.RefreshTokenService;
import com.finpay.security.SecurityUtil;
import com.finpay.security.TokenBlacklist;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;
    private final AuditService auditService;
    private final TokenBlacklist tokenBlacklist;
    private final LoginAttemptService loginAttemptService;
    private final RefreshTokenService refreshTokenService;
    private final FinpayMetrics metrics;
    private final AccountService accountService;

    /**
     * What a successful sign-in produces: the public user data for the response body and the two
     * tokens, which the controller puts in HttpOnly cookies (they never go in the body).
     */
    public record Session(AuthResponse user, String accessToken, String refreshToken) {
    }

    @Transactional
    public Session register(RegisterRequest request) {
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        log.info("Registering new user: {}", email);

        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("Email already registered");
        }

        if (request.getDocumentNumber() != null &&
                userRepository.existsByDocumentNumber(request.getDocumentNumber())) {
            throw new IllegalArgumentException("Document number already registered");
        }

        User user = User.builder()
                .email(email)
                .password(passwordEncoder.encode(request.getPassword()))
                .fullName(request.getFullName())
                .documentNumber(request.getDocumentNumber())
                .role(User.UserRole.USER)
                .enabled(true)
                .accountNonLocked(true)
                .build();

        user = userRepository.saveAndFlush(user);

        // Create wallet for user
        Wallet wallet = Wallet.builder()
                .walletNumber(generateWalletNumber())
                .balance(BigDecimal.ZERO)
                .currency(Currency.BRL)
                .status(Wallet.WalletStatus.ACTIVE)
                .user(user)
                .build();

        wallet = walletRepository.save(wallet);
        user.setWallet(wallet);
        // Flush so the user row exists before the refresh token (plain JDBC) references it via FK.
        user = userRepository.saveAndFlush(user);

        log.info("User registered successfully with ID: {}", user.getId());

        accountService.sendVerification(user);

        return newSession(user);
    }

    public Session login(LoginRequest request) {
        log.info("Login attempt for user: {}", request.getEmail());

        // Refused before the password is checked while the account is serving a lockout.
        try {
            loginAttemptService.assertNotLocked(request.getEmail());
        } catch (AccountTemporarilyLockedException ex) {
            metrics.loginAttempt("locked_out");
            throw ex;
        }

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword())
            );
        } catch (BadCredentialsException ex) {
            // Only wrong passwords count (disabled/locked accounts throw other exceptions).
            metrics.loginAttempt("bad_credentials");
            loginAttemptService.recordFailure(request.getEmail());
            throw ex;
        } catch (AuthenticationException ex) {
            // Disabled, locked or expired account.
            metrics.loginAttempt("rejected");
            throw ex;
        }
        loginAttemptService.recordSuccess(request.getEmail());

        SecurityContextHolder.getContext().setAuthentication(authentication);

        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new UserNotFoundException("User not found"));

        if (!user.isEnabled()) {
            metrics.loginAttempt("rejected");
            throw new IllegalArgumentException("User account is disabled");
        }

        if (!user.isAccountNonLocked()) {
            metrics.loginAttempt("rejected");
            throw new IllegalArgumentException("User account is locked");
        }

        metrics.loginAttempt("success");
        return newSession(user);
    }

    /**
     * Swaps a valid refresh token for a fresh access token and a rotated refresh token. The old
     * refresh token stops working; presenting it again revokes the whole session (reuse detection).
     */
    public Session refresh(String refreshToken) {
        RefreshTokenService.Rotated rotated = refreshTokenService.rotate(refreshToken)
                .orElseThrow(InvalidRefreshTokenException::new);

        User user = userRepository.findById(rotated.userId())
                .orElseThrow(InvalidRefreshTokenException::new);

        // A refresh must not resurrect a session of an account disabled or locked since login.
        if (!user.isEnabled() || !user.isAccountNonLocked()) {
            refreshTokenService.revokeAllForUser(user.getId());
            throw new InvalidRefreshTokenException();
        }

        return new Session(toResponse(user), tokenProvider.generateToken(user), rotated.newToken());
    }

    /** The signed-in user, for the SPA to learn who it is after a page reload (it cannot read the cookie). */
    public AuthResponse currentUser() {
        return toResponse(userRepository.findById(SecurityUtil.getCurrentUserId())
                .orElseThrow(() -> new UserNotFoundException("User not found")));
    }

    /**
     * Revokes the presented access token (by its jti) until it would have expired anyway, and ends
     * the refresh-token family, so the session stops working immediately instead of living out
     * its lifetime.
     */
    public void logout(String accessToken, String refreshToken) {
        log.info("Logout attempt");

        String token = accessToken;
        if (token != null && !token.isBlank() && tokenProvider.validateToken(token)) {
            Claims claims = tokenProvider.parseClaims(token);
            tokenBlacklist.revoke(claims.getId(), claims.getExpiration().toInstant());
        }

        refreshTokenService.revokeFamilyOf(refreshToken);

        // The JWT filter has already populated the security context if the token was valid;
        // otherwise the entry is attributed to SYSTEM.
        String userId = SecurityUtil.getCurrentUserIdOrNull();
        auditService.logAction("LOGOUT", "User", userId, null, null, "User logged out");
    }

    /** Changes the password, ends every other session and keeps this browser signed in. */
    public Session changePassword(String currentPassword, String newPassword) {
        return newSession(accountService.changePassword(currentPassword, newPassword));
    }

    private Session newSession(User user) {
        return new Session(toResponse(user), tokenProvider.generateToken(user), refreshTokenService.issue(user.getId()));
    }

    private static AuthResponse toResponse(User user) {
        return AuthResponse.builder()
                .userId(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .role(user.getRole().name())
                .emailVerified(user.isEmailVerified())
                .build();
    }

    private static final int WALLET_NUMBER_ATTEMPTS = 5;

    /**
     * "WP" + 16 hex chars (64 bits; fits the VARCHAR(20) column). The previous 8 chars (32 bits)
     * reach a ~50% collision chance at roughly 77k wallets. The existence check is a cheap guard;
     * the UNIQUE constraint remains the real protection (a violation surfaces as HTTP 409).
     */
    private String generateWalletNumber() {
        for (int attempt = 0; attempt < WALLET_NUMBER_ATTEMPTS; attempt++) {
            String candidate = "WP" + UUID.randomUUID().toString().replace("-", "")
                    .substring(0, 16).toUpperCase();
            if (!walletRepository.existsByWalletNumber(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not allocate a wallet number. Please retry.");
    }
}