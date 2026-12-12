package com.finpay.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;

import static org.assertj.core.api.Assertions.assertThat;

class SameSiteCsrfTokenRepositoryTest {

    private CsrfToken save(boolean secure, MockHttpServletResponse response) {
        CookieCsrfTokenRepository delegate = CookieCsrfTokenRepository.withHttpOnlyFalse();
        delegate.setCookiePath("/");
        SameSiteCsrfTokenRepository repo = new SameSiteCsrfTokenRepository(delegate, secure);
        MockHttpServletRequest request = new MockHttpServletRequest();
        CsrfToken token = repo.generateToken(request);
        repo.saveToken(token, request, response);
        return token;
    }

    @Test
    void xsrfCookieIsReadableAndSameSiteStrict() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        CsrfToken token = save(false, response);

        String header = response.getHeader("Set-Cookie");
        assertThat(header).startsWith("XSRF-TOKEN=" + token.getToken())
                .contains("Path=/", "SameSite=Strict")
                .doesNotContain("HttpOnly", "Secure");
    }

    @Test
    void xsrfCookieIsSecureWhenSessionCookiesAre() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        save(true, response);

        assertThat(response.getHeader("Set-Cookie")).contains("Secure", "SameSite=Strict");
    }

    @Test
    void xsrfCookieStaysReadableFromTheResponse() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        save(false, response);

        assertThat(response.getCookie("XSRF-TOKEN")).isNotNull();
        assertThat(response.getCookie("XSRF-TOKEN").isHttpOnly()).isFalse();
    }
}
