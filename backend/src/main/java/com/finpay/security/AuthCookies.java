package com.finpay.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;

/**
 * Builds and reads the session cookies.
 * <p>
 * The tokens live in {@code HttpOnly} cookies so JavaScript (and therefore an XSS payload) can
 * never read them, unlike a token kept in {@code localStorage}.
 * <ul>
 *   <li><b>Access token</b> ({@value #ACCESS_COOKIE}): short-lived JWT, sent to the whole API.</li>
 *   <li><b>Refresh token</b> ({@value #REFRESH_COOKIE}): long-lived opaque token, scoped to
 *       {@code /auth} so it is not attached to ordinary API calls.</li>
 * </ul>
 * Both are {@code SameSite=Strict} (the browser never sends them on cross-site requests) and
 * {@code Secure} unless {@code finpay.auth.cookie.secure=false} (plain-HTTP local development).
 * <p>
 * Non-browser clients may keep sending {@code Authorization: Bearer <access token>}.
 */
@Component
public class AuthCookies {

    public static final String ACCESS_COOKIE = "finpay_at";
    public static final String REFRESH_COOKIE = "finpay_rt";

    private static final String BEARER_PREFIX = "Bearer ";

    private final boolean secure;
    private final String accessPath;
    private final String refreshPath;
    private final Duration accessMaxAge;
    private final Duration refreshMaxAge;

    public AuthCookies(
            @Value("${finpay.auth.cookie.secure:true}") boolean secure,
            @Value("${server.servlet.context-path:}") String contextPath,
            @Value("${jwt.expiration}") long accessTokenMillis,
            @Value("${finpay.auth.refresh-token.ttl-days:7}") long refreshTokenDays) {
        this.secure = secure;
        String base = basePath(contextPath);
        this.accessPath = base.isEmpty() ? "/" : base;
        this.refreshPath = base + "/auth";
        this.accessMaxAge = Duration.ofMillis(accessTokenMillis);
        this.refreshMaxAge = Duration.ofDays(refreshTokenDays);
    }

    /** "/api/" and "/api" become "/api"; "/" and "" become "". */
    static String basePath(String contextPath) {
        if (contextPath == null) {
            return "";
        }
        String path = contextPath.trim();
        while (path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        return path;
    }

    public void addSession(HttpServletResponse response, String accessToken, String refreshToken) {
        response.addHeader(HttpHeaders.SET_COOKIE, build(ACCESS_COOKIE, accessToken, accessPath, accessMaxAge).toString());
        response.addHeader(HttpHeaders.SET_COOKIE, build(REFRESH_COOKIE, refreshToken, refreshPath, refreshMaxAge).toString());
    }

    public void clear(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, build(ACCESS_COOKIE, "", accessPath, Duration.ZERO).toString());
        response.addHeader(HttpHeaders.SET_COOKIE, build(REFRESH_COOKIE, "", refreshPath, Duration.ZERO).toString());
    }

    private ResponseCookie build(String name, String value, String path, Duration maxAge) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path(path)
                .maxAge(maxAge)
                .build();
    }

    /**
     * The access token of a request: the {@code Authorization: Bearer} header when present
     * (API clients, tests), otherwise the access cookie (the browser app).
     */
    public static String resolveAccessToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (StringUtils.hasText(header) && header.startsWith(BEARER_PREFIX)) {
            return header.substring(BEARER_PREFIX.length());
        }
        return cookieValue(request, ACCESS_COOKIE);
    }

    public static String readRefreshToken(HttpServletRequest request) {
        return cookieValue(request, REFRESH_COOKIE);
    }

    /** True when the request carries its credentials in the Authorization header (not ambient cookies). */
    public static boolean hasBearerHeader(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        return StringUtils.hasText(header) && header.startsWith(BEARER_PREFIX);
    }

    private static String cookieValue(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName()) && StringUtils.hasText(cookie.getValue())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
