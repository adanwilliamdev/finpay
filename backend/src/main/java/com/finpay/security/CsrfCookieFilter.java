package com.finpay.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Spring Security loads the CSRF token lazily, so on its own the {@code XSRF-TOKEN} cookie would
 * only appear once something reads the token. Touching it here makes every response carry the
 * cookie, which the SPA (axios) echoes back in the {@code X-XSRF-TOKEN} header on unsafe requests.
 * <p>
 * Not a Spring bean on purpose: it is registered in the security chain only (SecurityConfig).
 */
final class CsrfCookieFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (token != null) {
            // Reading the value forces the deferred token to be generated and written to the cookie.
            token.getToken();
        }
        filterChain.doFilter(request, response);
    }
}
