package com.finpay.dto.request;

import com.finpay.entity.Transaction.TransactionStatus;
import com.finpay.entity.Transaction.TransactionType;

import java.time.Instant;

/**
 * Optional filters for a wallet's transaction history. Every field may be null (= no filter).
 * <ul>
 *   <li>{@code from} is inclusive and {@code to} is exclusive, so a client can ask for a whole
 *       day with {@code from=2026-12-01T00:00:00Z&to=2026-12-02T00:00:00Z};</li>
 *   <li>{@code search} is a case-insensitive "contains" on the transaction id and the
 *       description (blank is treated as no filter).</li>
 * </ul>
 */
public record TransactionFilter(TransactionType type,
                                TransactionStatus status,
                                Instant from,
                                Instant to,
                                String search) {

    public static final int MAX_SEARCH_LENGTH = 100;

    public TransactionFilter {
        if (from != null && to != null && !from.isBefore(to)) {
            throw new IllegalArgumentException("'from' must be before 'to'");
        }
        if (search != null) {
            search = search.trim();
            if (search.isEmpty()) {
                search = null;
            } else if (search.length() > MAX_SEARCH_LENGTH) {
                throw new IllegalArgumentException(
                        "'search' must have at most " + MAX_SEARCH_LENGTH + " characters");
            }
        }
    }

    public static TransactionFilter none() {
        return new TransactionFilter(null, null, null, null, null);
    }
}
