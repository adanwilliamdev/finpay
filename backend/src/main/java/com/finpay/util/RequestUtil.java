package com.finpay.util;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Extracts client metadata (IP / user agent) from an HTTP request in a way that always
 * yields a value that fits the NOT NULL columns of transactions and audit_logs.
 * <p>
 * Both helpers accept {@code null} so callers running outside an HTTP request
 * (seed jobs, schedulers, tests) don't need special handling.
 */
public final class RequestUtil {

    /** Column size of ip_address (fits an IPv6 literal). */
    private static final int MAX_IP_LENGTH = 45;
    private static final String UNKNOWN = "unknown";

    /**
     * Mirrors {@code finpay.rate-limit.trust-forwarded-for} (set at startup by ClientIpConfig).
     * X-Forwarded-For is client-controlled, so by default it is ignored; otherwise anyone could
     * write an arbitrary IP into the transaction and audit trail.
     */
    private static volatile boolean trustForwardedFor = false;

    private RequestUtil() {
    }

    public static void setTrustForwardedFor(boolean trust) {
        trustForwardedFor = trust;
    }

    public static String getClientIp(HttpServletRequest request) {
        if (request == null) {
            return UNKNOWN;
        }
        String ip = resolveIp(request.getHeader("X-Forwarded-For"), request.getRemoteAddr(), trustForwardedFor);
        if (ip == null || ip.isBlank()) {
            return UNKNOWN;
        }
        return ip.length() > MAX_IP_LENGTH ? ip.substring(0, MAX_IP_LENGTH) : ip;
    }

    /**
     * Pure rule, kept separate for testing. Behind a trusted proxy the LAST hop is the one that
     * proxy appended; earlier hops may have been forged by the caller.
     */
    static String resolveIp(String forwardedFor, String remoteAddr, boolean trustForwarded) {
        if (trustForwarded && forwardedFor != null && !forwardedFor.isBlank()) {
            String[] hops = forwardedFor.split(",");
            String last = hops[hops.length - 1].trim();
            if (!last.isEmpty()) {
                return last;
            }
        }
        return remoteAddr;
    }

    public static String getUserAgent(HttpServletRequest request) {
        if (request == null) {
            return UNKNOWN;
        }
        String userAgent = request.getHeader("User-Agent");
        return (userAgent == null || userAgent.isBlank()) ? UNKNOWN : userAgent;
    }
}
