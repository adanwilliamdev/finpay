package com.finpay.security.ratelimit;

import com.finpay.security.SecurityUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

/**
 * Throttles the money-moving endpoints (deposit, withdraw, transfer, reverse) per AUTHENTICATED
 * USER, not per IP: users behind one NAT must not starve each other, and one user rotating
 * addresses must not escape the limit.
 * <p>
 * Without it a script could submit thousands of requests that the business rules reject
 * (insufficient balance, ...), and every rejection is persisted as an audit entry, so the
 * audit trail would grow without bound.
 * <p>
 * Runs in the Spring Security chain AFTER the JWT filter (it needs the authenticated principal);
 * unauthenticated requests pass straight through and are answered 401 by the security layer.
 * It lives in the security chain only: Boot's automatic registration as a plain servlet filter is
 * switched off in SecurityConfig (same as {@link RateLimitFilter}).
 * <p>
 * Counters live in memory or in Redis ({@code finpay.rate-limit.store}), like {@link RateLimitFilter}.
 */
@Component
@Slf4j
public class TransactionRateLimitFilter extends OncePerRequestFilter {

    private final boolean enabled;
    private final RateLimiter limiter;
    /** Separate budget: looking up recipients must be slow enough to make harvesting names useless. */
    private final RateLimiter lookupLimiter;

    /** Production constructor: the counters live where {@code finpay.rate-limit.store} says (memory or Redis). */
    @Autowired
    public TransactionRateLimitFilter(
            @Value("${finpay.rate-limit.enabled:true}") boolean enabled,
            @Value("${finpay.rate-limit.transactions.max-requests:30}") int maxRequests,
            @Value("${finpay.rate-limit.transactions.window-seconds:60}") int windowSeconds,
            RateLimiterFactory limiters) {
        this(enabled, limiters.create("transactions", maxRequests, Duration.ofSeconds(windowSeconds)),
                limiters.create("wallet-lookup", 20, Duration.ofSeconds(60)));
    }

    /** In-memory limiter (unit tests, or no shared store available). */
    public TransactionRateLimitFilter(boolean enabled, int maxRequests, int windowSeconds) {
        this(enabled, new RateLimiter(maxRequests, Duration.ofSeconds(windowSeconds)),
                new RateLimiter(maxRequests, Duration.ofSeconds(windowSeconds)));
    }

    private TransactionRateLimitFilter(boolean enabled, RateLimiter limiter, RateLimiter lookupLimiter) {
        this.enabled = enabled;
        this.limiter = limiter;
        this.lookupLimiter = lookupLimiter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        // Password change and verification e-mails share the budget: both can be abused in a loop.
        boolean moneyMovement = HttpMethod.POST.matches(request.getMethod())
                && (isMoneyMovement(path) || "/auth/change-password".equals(path)
                || "/auth/resend-verification".equals(path));
        return !enabled || !(moneyMovement || isLookup(request));
    }

    private static boolean isLookup(HttpServletRequest request) {
        return HttpMethod.GET.matches(request.getMethod())
                && "/wallets/lookup".equals(request.getServletPath());
    }

    static boolean isMoneyMovement(String path) {
        if (path == null) {
            return false;
        }
        return "/transactions/deposit".equals(path)
                || "/transactions/withdraw".equals(path)
                || "/transactions/transfer".equals(path)
                || (path.startsWith("/transactions/")
                && (path.endsWith("/reverse") || path.contains("/reversal-request")));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String userId = SecurityUtil.getCurrentUserIdOrNull();
        if (userId == null) {
            chain.doFilter(request, response);
            return;
        }

        RateLimiter.Decision decision = (isLookup(request) ? lookupLimiter : limiter).tryAcquire(userId);
        if (decision.allowed()) {
            chain.doFilter(request, response);
            return;
        }

        log.warn("Transaction rate limit exceeded on {} for user {}", request.getServletPath(), userId);
        response.setStatus(429);
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(decision.retryAfterSeconds()));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        // Same shape as GlobalExceptionHandler.ErrorResponse so the frontend reads it the same way.
        response.getWriter().write(String.format(
                "{\"timestamp\":\"%s\",\"status\":429,\"error\":\"Too Many Requests\","
                        + "\"message\":\"Too many transaction requests. Try again in %d seconds.\",\"path\":\"%s\"}",
                Instant.now(), decision.retryAfterSeconds(), request.getServletPath()));
    }

    @Scheduled(fixedDelay = 300_000L)
    public void purgeExpired() {
        int removed = limiter.purgeExpired() + lookupLimiter.purgeExpired();
        if (removed > 0) {
            log.debug("Purged {} expired transaction rate-limit windows", removed);
        }
    }
}
