package com.finpay.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finpay.security.AuthCookies;
import com.finpay.support.AbstractPostgresIntegrationTest;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The cookie-based session end to end: HttpOnly cookies instead of a token in the body, CSRF
 * protection for cookie-authenticated writes, refresh-token rotation with reuse detection, logout.
 */
@AutoConfigureMockMvc
@TestPropertySource(properties = "finpay.auth.refresh-token.reuse-grace-seconds=0")
class AuthSessionApiTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    private record Signed(MvcResult result, String email) {
        Cookie access() {
            return result.getResponse().getCookie(AuthCookies.ACCESS_COOKIE);
        }

        Cookie refresh() {
            return result.getResponse().getCookie(AuthCookies.REFRESH_COOKIE);
        }
    }

    private Signed register() throws Exception {
        String email = "session-" + UUID.randomUUID() + "@example.com";
        String body = objectMapper.writeValueAsString(Map.of(
                "fullName", "Session Tester", "email", email, "password", "Str0ng@Pass"));
        MvcResult result = mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn();
        return new Signed(result, email);
    }

    @Test
    void registrationSetsHttpOnlyCookiesAndKeepsTokensOutOfTheBody() throws Exception {
        Signed signed = register();

        JsonNode json = objectMapper.readTree(signed.result().getResponse().getContentAsString());
        assertThat(json.has("token")).isFalse();
        assertThat(json.get("email").asText()).isEqualTo(signed.email());

        assertThat(signed.access()).isNotNull();
        assertThat(signed.access().isHttpOnly()).isTrue();
        assertThat(signed.refresh()).isNotNull();
        assertThat(signed.refresh().isHttpOnly()).isTrue();
        assertThat(signed.refresh().getPath()).endsWith("/auth");
        assertThat(signed.result().getResponse().getHeaders("Set-Cookie"))
                .allMatch(h -> h.contains("SameSite=Strict"));
    }

    @Test
    void meReturnsTheSignedInUserFromTheCookie() throws Exception {
        Signed signed = register();

        mockMvc.perform(get("/auth/me").cookie(signed.access()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email", is(signed.email())));
    }

    @Test
    void meWithoutASessionIsUnauthorized() throws Exception {
        mockMvc.perform(get("/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void cookieAuthenticatedWritesNeedTheCsrfToken() throws Exception {
        Signed signed = register();
        String userId = objectMapper.readTree(signed.result().getResponse().getContentAsString()).get("userId").asText();
        MvcResult wallet = mockMvc.perform(get("/wallets/user/" + userId).cookie(signed.access()))
                .andExpect(status().isOk()).andReturn();
        String walletId = objectMapper.readTree(wallet.getResponse().getContentAsString()).get("id").asText();
        String deposit = objectMapper.writeValueAsString(
                Map.of("walletId", walletId, "amount", new BigDecimal("10.00")));

        // Session cookie alone (what a forged cross-site request would look like): refused.
        mockMvc.perform(post("/transactions/deposit").cookie(signed.access())
                        .contentType(MediaType.APPLICATION_JSON).content(deposit))
                .andExpect(status().isForbidden());

        // Cookie + matching X-XSRF-TOKEN header (what the SPA sends): accepted.
        mockMvc.perform(post("/transactions/deposit").cookie(signed.access(), new Cookie("XSRF-TOKEN", "csrf-value"))
                        .header("X-XSRF-TOKEN", "csrf-value")
                        .contentType(MediaType.APPLICATION_JSON).content(deposit))
                .andExpect(status().isOk());
    }

    @Test
    void responsesCarryTheReadableXsrfCookie() throws Exception {
        MvcResult result = mockMvc.perform(get("/auth/me")).andExpect(status().isUnauthorized()).andReturn();

        Cookie xsrf = result.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrf).isNotNull();
        assertThat(xsrf.isHttpOnly()).isFalse();
        assertThat(xsrf.getPath()).isEqualTo("/");
    }

    /**
     * MockMvc never forwards to /error, so the tests above see a CSRF denial as a plain 403. A real
     * container answers sendError() with an ERROR dispatch to /error that runs the security chain
     * again, anonymously. That page used to require authentication, which turned every rejection
     * made in the filter chain (CSRF denial, escaped exception) into an empty 401. This simulates
     * that second pass: the status the container is reporting must come through unchanged.
     */
    @Test
    void errorDispatchReportsTheRealStatusInsteadOfAnEmpty401() throws Exception {
        mockMvc.perform(get("/error")
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 403)
                        .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/api/transactions/x/reverse")
                        .with(request -> {
                            request.setDispatcherType(DispatcherType.ERROR);
                            return request;
                        }))
                .andExpect(status().isForbidden());
    }

    @Test
    void errorPageIsNotReachableAsAnOrdinaryAnonymousRequest() throws Exception {
        // Only the ERROR dispatch is open: a direct anonymous request to /error is still refused.
        mockMvc.perform(get("/error")).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshRotatesTheRefreshCookie() throws Exception {
        Signed signed = register();

        MvcResult refreshed = mockMvc.perform(post("/auth/refresh").cookie(signed.refresh()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email", is(signed.email())))
                .andReturn();

        Cookie newAccess = refreshed.getResponse().getCookie(AuthCookies.ACCESS_COOKIE);
        Cookie newRefresh = refreshed.getResponse().getCookie(AuthCookies.REFRESH_COOKIE);
        assertThat(newAccess).isNotNull();
        assertThat(newRefresh).isNotNull();
        assertThat(newRefresh.getValue()).isNotEqualTo(signed.refresh().getValue());
        mockMvc.perform(get("/auth/me").cookie(newAccess)).andExpect(status().isOk());
    }

    @Test
    void aStolenRefreshTokenKillsTheWholeSession() throws Exception {
        Signed signed = register();
        Cookie stolen = signed.refresh();
        Cookie legitimateNext = mockMvc.perform(post("/auth/refresh").cookie(stolen))
                .andExpect(status().isOk()).andReturn()
                .getResponse().getCookie(AuthCookies.REFRESH_COOKIE);

        // The thief replays the old token: refused, and the session is revoked...
        mockMvc.perform(post("/auth/refresh").cookie(stolen)).andExpect(status().isUnauthorized());

        // ...including the token the real user just received.
        mockMvc.perform(post("/auth/refresh").cookie(legitimateNext)).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshWithoutACookieIsUnauthorized() throws Exception {
        mockMvc.perform(post("/auth/refresh")).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutClearsTheCookiesAndRevokesBothTokens() throws Exception {
        Signed signed = register();

        MvcResult logout = mockMvc.perform(post("/auth/logout").cookie(signed.access(), signed.refresh()))
                .andExpect(status().isOk()).andReturn();

        assertThat(logout.getResponse().getCookie(AuthCookies.ACCESS_COOKIE).getMaxAge()).isZero();
        assertThat(logout.getResponse().getCookie(AuthCookies.REFRESH_COOKIE).getMaxAge()).isZero();
        // Even a copy of the old cookies is dead server-side.
        mockMvc.perform(get("/auth/me").cookie(signed.access())).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/auth/refresh").cookie(signed.refresh())).andExpect(status().isUnauthorized());
    }
}
