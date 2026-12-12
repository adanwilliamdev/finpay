package com.finpay.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;

/**
 * Wraps {@link CookieCsrfTokenRepository} so the {@code XSRF-TOKEN} cookie always carries
 * {@code SameSite=Strict} (and {@code Secure} when session cookies are Secure), however the
 * delegate writes it (servlet cookie or Set-Cookie header). The delegate's own cookie customizer
 * is not honoured by every Spring Security version: the cookie went out with only {@code Path=/}.
 * <p>
 * Done inside the repository (not in a filter) so it does not depend on filter ordering.
 */
final class SameSiteCsrfTokenRepository implements CsrfTokenRepository {

    private static final String XSRF_COOKIE = "XSRF-TOKEN";

    private final CookieCsrfTokenRepository delegate;
    private final boolean secure;

    SameSiteCsrfTokenRepository(CookieCsrfTokenRepository delegate, boolean secure) {
        this.delegate = delegate;
        this.secure = secure;
    }

    @Override
    public CsrfToken generateToken(HttpServletRequest request) {
        return delegate.generateToken(request);
    }

    @Override
    public void saveToken(CsrfToken token, HttpServletRequest request, HttpServletResponse response) {
        delegate.saveToken(token, request, new Wrapper(response, secure));
    }

    @Override
    public CsrfToken loadToken(HttpServletRequest request) {
        return delegate.loadToken(request);
    }

    private static final class Wrapper extends HttpServletResponseWrapper {

        private final boolean secure;

        Wrapper(HttpServletResponse response, boolean secure) {
            super(response);
            this.secure = secure;
        }

        /**
         * Re-emits the XSRF cookie as a {@code Set-Cookie} header built by {@link ResponseCookie}.
         * Setting {@code SameSite} as a servlet-cookie attribute is not reliable: the container (or
         * MockMvc's response) may drop it and write only {@code Path=/}. A header is written verbatim.
         */
        @Override
        public void addCookie(Cookie cookie) {
            if (!XSRF_COOKIE.equals(cookie.getName())) {
                super.addCookie(cookie);
                return;
            }
            ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(cookie.getName(), cookie.getValue())
                    .path(cookie.getPath() != null ? cookie.getPath() : "/")
                    .httpOnly(cookie.isHttpOnly())
                    .secure(secure || cookie.getSecure())
                    .sameSite("Strict");
            if (cookie.getMaxAge() >= 0) {
                builder.maxAge(cookie.getMaxAge());
            }
            if (cookie.getDomain() != null) {
                builder.domain(cookie.getDomain());
            }
            super.addHeader(HttpHeaders.SET_COOKIE, builder.build().toString());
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
