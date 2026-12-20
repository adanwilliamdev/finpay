package com.finpay.observability;

import org.slf4j.MDC;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * The correlation ID ties together everything one HTTP request leaves behind: its log lines
 * (MDC key {@value #MDC_KEY}, a JSON field in the structured log), the response header
 * {@value #HEADER} and the {@code correlation_id} column of every {@code audit_logs} row it writes.
 * <p>
 * A caller (or the proxy in front of the API) may supply one in the {@value #HEADER} request header,
 * so a request can be followed across systems. The value ends up in logs and in the database, so
 * anything that is not a short, plain identifier is discarded and replaced by a generated one.
 * That keeps CR/LF (log forging) and oversized values out of the logs and the audit trail.
 */
public final class CorrelationId {

    public static final String HEADER = "X-Correlation-ID";
    public static final String MDC_KEY = "correlationId";
    /** MDC key of the authenticated user's ID, set by the JWT filter. */
    public static final String MDC_USER_KEY = "userId";
    public static final String REQUEST_ATTRIBUTE = CorrelationId.class.getName() + ".ID";

    /** Fits audit_logs.correlation_id VARCHAR(64). */
    static final int MAX_LENGTH = 64;
    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9._-]{1," + MAX_LENGTH + "}");

    private CorrelationId() {
    }

    /** The caller's value when it is a plain identifier, otherwise a new random one. */
    public static String resolve(String candidate) {
        if (candidate != null) {
            String trimmed = candidate.trim();
            if (VALID.matcher(trimmed).matches()) {
                return trimmed;
            }
        }
        return generate();
    }

    public static String generate() {
        return UUID.randomUUID().toString();
    }

    /** The ID of the request being served by this thread, or null outside a request (jobs, tests). */
    public static String current() {
        return MDC.get(MDC_KEY);
    }
}
