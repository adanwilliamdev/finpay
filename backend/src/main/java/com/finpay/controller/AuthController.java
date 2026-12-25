package com.finpay.controller;

import com.finpay.dto.request.ChangePasswordRequest;
import com.finpay.dto.request.ForgotPasswordRequest;
import com.finpay.dto.request.LoginRequest;
import com.finpay.dto.request.ResetPasswordRequest;
import com.finpay.dto.request.VerifyEmailRequest;
import com.finpay.dto.request.RegisterRequest;
import com.finpay.dto.response.AuthResponse;
import com.finpay.security.AuthCookies;
import com.finpay.service.AccountService;
import com.finpay.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Sign-in endpoints. The tokens are delivered as HttpOnly cookies, never in the response body.
 */
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final AuthCookies authCookies;
    private final AccountService accountService;

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request,
                                                 HttpServletResponse response) {
        return respond(authService.register(request), response);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request,
                                              HttpServletResponse response) {
        return respond(authService.login(request), response);
    }

    /** Exchanges the refresh cookie for a new access cookie and a rotated refresh cookie. */
    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(HttpServletRequest request, HttpServletResponse response) {
        return respond(authService.refresh(AuthCookies.readRefreshToken(request)), response);
    }

    /** Who is signed in. 401 when the access cookie is missing or expired (the SPA then tries /refresh). */
    @GetMapping("/me")
    public ResponseEntity<AuthResponse> me() {
        return ResponseEntity.ok(authService.currentUser());
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<Void> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        accountService.forgotPassword(request.email());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request,
                                              HttpServletResponse response) {
        accountService.resetPassword(request.token(), request.password());
        authCookies.clear(response);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/verify-email")
    public ResponseEntity<Void> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        accountService.verifyEmail(request.token());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/resend-verification")
    public ResponseEntity<Void> resendVerification() {
        accountService.resendVerification();
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/change-password")
    public ResponseEntity<AuthResponse> changePassword(@Valid @RequestBody ChangePasswordRequest request,
                                                       HttpServletResponse response) {
        return respond(authService.changePassword(request.currentPassword(), request.password()), response);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        authService.logout(AuthCookies.resolveAccessToken(request), AuthCookies.readRefreshToken(request));
        authCookies.clear(response);
        return ResponseEntity.ok().build();
    }

    private ResponseEntity<AuthResponse> respond(AuthService.Session session, HttpServletResponse response) {
        authCookies.addSession(response, session.accessToken(), session.refreshToken());
        return ResponseEntity.ok(session.user());
    }
}
