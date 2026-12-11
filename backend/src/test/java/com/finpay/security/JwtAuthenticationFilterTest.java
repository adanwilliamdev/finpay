package com.finpay.security;

import com.finpay.entity.User;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JwtAuthenticationFilterTest {

    private final JwtTokenProvider tokenProvider = mock(JwtTokenProvider.class);
    private final CustomUserDetailsService userDetailsService = mock(CustomUserDetailsService.class);
    private final TokenBlacklist blacklist = mock(TokenBlacklist.class);
    private final JwtAuthenticationFilter filter =
            new JwtAuthenticationFilter(tokenProvider, userDetailsService, blacklist);

    @BeforeEach
    void validToken() {
        SecurityContextHolder.clearContext();
        Claims claims = mock(Claims.class);
        when(claims.getId()).thenReturn("jti-1");
        when(claims.getSubject()).thenReturn("user@example.com");
        when(tokenProvider.validateToken("good-token")).thenReturn(true);
        when(tokenProvider.parseClaims("good-token")).thenReturn(claims);
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
    }

    private void runFilter() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer good-token");
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
    }

    private User user(boolean enabled, boolean nonLocked) {
        return User.builder().email("user@example.com").password("x").fullName("User Test")
                .role(User.UserRole.USER).enabled(enabled).accountNonLocked(nonLocked).build();
    }

    @Test
    void activeUserIsAuthenticated() throws Exception {
        when(userDetailsService.loadUserByUsername("user@example.com")).thenReturn(user(true, true));

        runFilter();

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
    }

    @Test
    void validTokenOfADisabledUserIsNotAuthenticated() throws Exception {
        when(userDetailsService.loadUserByUsername("user@example.com")).thenReturn(user(false, true));

        runFilter();

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void validTokenOfALockedUserIsNotAuthenticated() throws Exception {
        when(userDetailsService.loadUserByUsername("user@example.com")).thenReturn(user(true, false));

        runFilter();

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void revokedTokenIsNotAuthenticatedAndTheUserIsNeverLoaded() throws Exception {
        when(blacklist.isRevoked("jti-1")).thenReturn(true);
        when(userDetailsService.loadUserByUsername("user@example.com")).thenReturn(user(true, true));

        runFilter();

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(userDetailsService, never()).loadUserByUsername(anyString());
    }
}
