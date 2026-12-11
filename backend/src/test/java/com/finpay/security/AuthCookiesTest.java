package com.finpay.security;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AuthCookiesTest {

    private final AuthCookies cookies = new AuthCookies(true, "/api", 900_000L, 7);

    private static String header(List<String> headers, String cookieName) {
        return headers.stream().filter(h -> h.startsWith(cookieName + "=")).findFirst().orElseThrow();
    }

    @Test
    void sessionCookiesAreHttpOnlySecureAndSameSiteStrict() {
        MockHttpServletResponse response = new MockHttpServletResponse();

        cookies.addSession(response, "the-access-token", "the-refresh-token");

        List<String> headers = response.getHeaders("Set-Cookie");
        String access = header(headers, AuthCookies.ACCESS_COOKIE);
        String refresh = header(headers, AuthCookies.REFRESH_COOKIE);
        assertThat(access).contains("the-access-token", "HttpOnly", "Secure", "SameSite=Strict", "Path=/api", "Max-Age=900");
        assertThat(refresh).contains("the-refresh-token", "HttpOnly", "Secure", "SameSite=Strict", "Path=/api/auth", "Max-Age=604800");
    }

    @Test
    void secureFlagCanBeDisabledForLocalHttp() {
        AuthCookies local = new AuthCookies(false, "/api", 900_000L, 7);
        MockHttpServletResponse response = new MockHttpServletResponse();

        local.addSession(response, "a", "r");

        assertThat(response.getHeaders("Set-Cookie")).noneMatch(h -> h.contains("Secure"));
    }

    @Test
    void clearExpiresBothCookies() {
        MockHttpServletResponse response = new MockHttpServletResponse();

        cookies.clear(response);

        List<String> headers = response.getHeaders("Set-Cookie");
        assertThat(header(headers, AuthCookies.ACCESS_COOKIE)).contains("Max-Age=0");
        assertThat(header(headers, AuthCookies.REFRESH_COOKIE)).contains("Max-Age=0");
    }

    @Test
    void contextPathIsNormalised() {
        assertThat(AuthCookies.basePath("/api")).isEqualTo("/api");
        assertThat(AuthCookies.basePath("/api/")).isEqualTo("/api");
        assertThat(AuthCookies.basePath("/")).isEmpty();
        assertThat(AuthCookies.basePath("")).isEmpty();
        assertThat(AuthCookies.basePath(null)).isEmpty();
    }

    @Test
    void bearerHeaderWinsOverTheCookie() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer from-header");
        request.setCookies(new Cookie(AuthCookies.ACCESS_COOKIE, "from-cookie"));

        assertThat(AuthCookies.resolveAccessToken(request)).isEqualTo("from-header");
        assertThat(AuthCookies.hasBearerHeader(request)).isTrue();
    }

    @Test
    void cookieIsUsedWhenThereIsNoBearerHeader() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(AuthCookies.ACCESS_COOKIE, "from-cookie"));

        assertThat(AuthCookies.resolveAccessToken(request)).isEqualTo("from-cookie");
        assertThat(AuthCookies.hasBearerHeader(request)).isFalse();
    }

    @Test
    void nothingIsReturnedWhenThereAreNoCredentials() {
        MockHttpServletRequest request = new MockHttpServletRequest();

        assertThat(AuthCookies.resolveAccessToken(request)).isNull();
        assertThat(AuthCookies.readRefreshToken(request)).isNull();
    }

    @Test
    void refreshTokenIsReadFromItsOwnCookie() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(AuthCookies.ACCESS_COOKIE, "a"), new Cookie(AuthCookies.REFRESH_COOKIE, "r"));

        assertThat(AuthCookies.readRefreshToken(request)).isEqualTo("r");
    }
}
