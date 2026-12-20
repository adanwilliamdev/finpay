package com.finpay.observability;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Gives every request a correlation ID and exposes it through the MDC (so each log line of the
 * request carries it), the request attribute {@link CorrelationId#REQUEST_ATTRIBUTE} and the
 * {@code X-Correlation-ID} response header.
 * <p>
 * It runs before everything else, the Spring Security chain included, so rate-limit rejections
 * (429), authentication failures (401) and CSRF denials (403) are traceable too. The MDC is
 * cleared in {@code finally}: servlet threads are pooled, a leftover ID would leak into the next
 * request served by the same thread.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String id = CorrelationId.resolve(request.getHeader(CorrelationId.HEADER));

        MDC.put(CorrelationId.MDC_KEY, id);
        request.setAttribute(CorrelationId.REQUEST_ATTRIBUTE, id);
        response.setHeader(CorrelationId.HEADER, id);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(CorrelationId.MDC_KEY);
            MDC.remove(CorrelationId.MDC_USER_KEY);
        }
    }
}
