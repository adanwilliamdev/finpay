package com.finpay.security.ratelimit;

import com.finpay.entity.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;

/** Pure unit tests (no Spring context, no Docker). */
class TransactionRateLimitFilterTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private TransactionRateLimitFilter filter(boolean enabled, int max) {
        return new TransactionRateLimitFilter(enabled, max, 60);
    }

    private void authenticateAs(String userId) {
        User user = User.builder().id(userId).email(userId + "@example.com").password("x")
                .fullName("User Test").build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    private MockHttpServletResponse run(TransactionRateLimitFilter filter, String method, String servletPath)
            throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, "/api" + servletPath);
        request.setServletPath(servletPath);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test
    void returns429WithRetryAfterOnceTheUsersLimitIsExceeded() throws Exception {
        TransactionRateLimitFilter filter = filter(true, 2);
        authenticateAs("user-1");

        assertThat(run(filter, "POST", "/transactions/transfer").getStatus()).isEqualTo(200);
        assertThat(run(filter, "POST", "/transactions/transfer").getStatus()).isEqualTo(200);
        MockHttpServletResponse blocked = run(filter, "POST", "/transactions/transfer");

        assertThat(blocked.getStatus()).isEqualTo(429);
        assertThat(blocked.getHeader("Retry-After")).isNotNull();
        assertThat(blocked.getContentAsString()).contains("\"status\":429");
    }

    @Test
    void limitIsPerUserNotGlobal() throws Exception {
        TransactionRateLimitFilter filter = filter(true, 1);

        authenticateAs("user-1");
        run(filter, "POST", "/transactions/withdraw");
        assertThat(run(filter, "POST", "/transactions/withdraw").getStatus()).isEqualTo(429);

        authenticateAs("user-2");
        assertThat(run(filter, "POST", "/transactions/withdraw").getStatus()).isEqualTo(200);
    }

    @Test
    void allMoneyMovingEndpointsShareOneBucket() throws Exception {
        TransactionRateLimitFilter filter = filter(true, 3);
        authenticateAs("user-1");

        assertThat(run(filter, "POST", "/transactions/deposit").getStatus()).isEqualTo(200);
        assertThat(run(filter, "POST", "/transactions/withdraw").getStatus()).isEqualTo(200);
        assertThat(run(filter, "POST", "/transactions/abc-123/reverse").getStatus()).isEqualTo(200);
        assertThat(run(filter, "POST", "/transactions/transfer").getStatus()).isEqualTo(429);
    }

    @Test
    void readsAndOtherEndpointsAreNotThrottled() throws Exception {
        TransactionRateLimitFilter filter = filter(true, 1);
        authenticateAs("user-1");

        for (int i = 0; i < 5; i++) {
            assertThat(run(filter, "GET", "/transactions/wallet/w-1").getStatus()).isEqualTo(200);
            assertThat(run(filter, "GET", "/transactions/transfer").getStatus()).isEqualTo(200);
            assertThat(run(filter, "POST", "/auth/login").getStatus()).isEqualTo(200);
        }
    }

    @Test
    void unauthenticatedRequestsPassThroughForTheSecurityLayerToReject() throws Exception {
        TransactionRateLimitFilter filter = filter(true, 1);

        for (int i = 0; i < 3; i++) {
            assertThat(run(filter, "POST", "/transactions/transfer").getStatus()).isEqualTo(200);
        }
    }

    @Test
    void disabledFilterNeverThrottles() throws Exception {
        TransactionRateLimitFilter filter = filter(false, 1);
        authenticateAs("user-1");

        for (int i = 0; i < 3; i++) {
            assertThat(run(filter, "POST", "/transactions/transfer").getStatus()).isEqualTo(200);
        }
    }
}
