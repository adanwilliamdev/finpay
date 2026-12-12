package com.finpay.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Guarantees that the {@code XSRF-TOKEN} cookie carries {@code SameSite=Strict} (and {@code Secure}
 * when session cookies are Secure), whichever way Spring Security's CSRF repository writes it.
 * <p>
 * The repository's cookie customizer is not honoured by every Spring Security version, and the
 * cookie then went out with only {@code Path=/}. Registered BEFORE the CSRF filter so the
 * repository writes through this wrapper. Not a Spring bean: it lives in the security chain only.
 */
final class XsrfCookieAttributesFilter extends OncePerRequestFilter {

    private static final String XSRF_COOKIE = "XSRF-TOKEN";

    private final boolean secure;

    XsrfCookieAttributesFilter(boolean secure) {
        this.secure = secure;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        filterChain.doFilter(request, new Wrapper(response, secure));
    }

    private static final class Wrapper extends HttpServletResponseWrapper {

        private final boolean secure;

        Wrapper(HttpServletResponse response, boolean secure) {
            super(response);
            this.secure = secure;
        }

        @Override
        public void addCookie(Cookie cookie) {
            if (XSRF_COOKIE.equals(cookie.getName())) {
                if (secure) {
                    cookie.setSecure(true);
                }
                cookie.setAttribute("SameSite", "Strict");
            }
            super.addCookie(cookie);
        }

        @Override
        public void addHeader(String name, String value) {
            super.addHeader(name, isXsrfSetCookie(name, value) ? withAttributes(value) : value);
        }

        @Override
        public void setHeader(String name, String value) {
            super.setHeader(name, isXsrfSetCookie(name, value) ? withAttributes(value) : value);
        }

        private static boolean isXsrfSetCookie(String name, String value) {
            return HttpHeaders.SET_COOKIE.equalsIgnoreCase(name) && value != null
                    && value.startsWith(XSRF_COOKIE + "=");
        }

        private String withAttributes(String value) {
            String result = value;
            if (!result.toLowerCase().contains("samesite=")) {
                result += "; SameSite=Strict";
            }
            if (secure && !result.toLowerCase().contains("; secure")) {
                result += "; Secure";
            }
            return result;
        }
    }
}
