package com.finpay.service;

import com.finpay.dto.request.LoginRequest;
import com.finpay.dto.request.RegisterRequest;
import com.finpay.dto.response.AuthResponse;
import com.finpay.entity.User;
import com.finpay.entity.Wallet;
import com.finpay.exception.UserNotFoundException;
import com.finpay.repository.UserRepository;
import com.finpay.repository.WalletRepository;
import com.finpay.security.JwtTokenProvider;
import com.finpay.security.SecurityUtil;
import com.finpay.security.TokenBlacklist;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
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

    @Transactional
    public AuthResponse register(RegisterRequest request) {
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

        user = userRepository.save(user);

        // Create wallet for user
        Wallet wallet = Wallet.builder()
                .walletNumber(generateWalletNumber())
                .balance(BigDecimal.ZERO)
                .currency("BRL")
                .status(Wallet.WalletStatus.ACTIVE)
                .user(user)
                .build();

        wallet = walletRepository.save(wallet);
        user.setWallet(wallet);
        userRepository.save(user);

        log.info("User registered successfully with ID: {}", user.getId());

        // Generate token
        String token = tokenProvider.generateToken(user);

        return AuthResponse.builder()
                .token(token)
                .tokenType("Bearer")
                .userId(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .role(user.getRole().name())
                .build();
    }

    public AuthResponse login(LoginRequest request) {
        log.info("Login attempt for user: {}", request.getEmail());

        // Refused before the password is checked while the account is serving a lockout.
        loginAttemptService.assertNotLocked(request.getEmail());

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword())
            );
        } catch (BadCredentialsException ex) {
            // Only wrong passwords count (disabled/locked accounts throw other exceptions).
            loginAttemptService.recordFailure(request.getEmail());
            throw ex;
        }
        loginAttemptService.recordSuccess(request.getEmail());

        SecurityContextHolder.getContext().setAuthentication(authentication);

        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new UserNotFoundException("User not found"));

        if (!user.isEnabled()) {
            throw new IllegalArgumentException("User account is disabled");
        }

        if (!user.isAccountNonLocked()) {
            throw new IllegalArgumentException("User account is locked");
        }

        String token = tokenProvider.generateToken(user);

        return AuthResponse.builder()
                .token(token)
                .tokenType("Bearer")
                .userId(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .role(user.getRole().name())
                .build();
    }

    /**
     * Revokes the presented token (by its jti) until it would have expired anyway, so it
     * stops working immediately instead of living out its full lifetime.
     */
    public void logout(String authorizationHeader) {
        log.info("Logout attempt");

        String token = authorizationHeader;
        if (token != null && token.startsWith("Bearer ")) {
            token = token.substring(7);
        }

        if (token != null && !token.isBlank() && tokenProvider.validateToken(token)) {
            Claims claims = tokenProvider.parseClaims(token);
            tokenBlacklist.revoke(claims.getId(), claims.getExpiration().toInstant());
        }

        // The JWT filter has already populated the security context if the token was valid;
        // otherwise the entry is attributed to SYSTEM.
        String userId = SecurityUtil.getCurrentUserIdOrNull();
        auditService.logAction("LOGOUT", "User", userId, null, null, "User logged out");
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