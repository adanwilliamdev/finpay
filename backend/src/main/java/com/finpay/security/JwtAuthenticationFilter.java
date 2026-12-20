package com.finpay.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import com.finpay.observability.CorrelationId;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@RequiredArgsConstructor
@Slf4j
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenProvider tokenProvider;
    private final CustomUserDetailsService userDetailsService;
    private final TokenBlacklist tokenBlacklist;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            String token = getJwtFromRequest(request);

            if (StringUtils.hasText(token) && tokenProvider.validateToken(token)) {
                Claims claims = tokenProvider.parseClaims(token);

                if (tokenBlacklist.isRevoked(claims.getId())) {
                    // Logged out: the token is still cryptographically valid, but must not work.
                    log.debug("Rejected revoked token {}", claims.getId());
                } else {
                    String username = claims.getSubject();

                    UserDetails userDetails = userDetailsService.loadUserByUsername(username);

                    // Login already checks these flags, but a token issued before the account was
                    // disabled/locked would otherwise keep working until it expires.
                    if (!userDetails.isEnabled() || !userDetails.isAccountNonLocked()
                            || !userDetails.isAccountNonExpired() || !userDetails.isCredentialsNonExpired()) {
                        log.debug("Rejected token of unusable account {}", username);
                    } else {
                        UsernamePasswordAuthenticationToken authentication =
                                new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
                        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

                        SecurityContextHolder.getContext().setAuthentication(authentication);
                        // From here on every log line of the request names the user (cleared by CorrelationIdFilter).
                        String userId = SecurityUtil.getCurrentUserIdOrNull();
                        if (userId != null) {
                            MDC.put(CorrelationId.MDC_USER_KEY, userId);
                        }
                        log.debug("Set authentication for user: {}", username);
                    }
                }
            }
        } catch (Exception ex) {
            log.error("Could not set user authentication in security context", ex);
        }

        filterChain.doFilter(request, response);
    }

    /** Authorization header (API clients) first, otherwise the HttpOnly access cookie (the browser app). */
    private String getJwtFromRequest(HttpServletRequest request) {
        return AuthCookies.resolveAccessToken(request);
    }
}
