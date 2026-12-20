package com.finpay.repository;

import com.finpay.dto.request.TransactionFilter;
import com.finpay.entity.Transaction;
import com.finpay.entity.Transaction.TransactionStatus;
import org.springframework.data.jpa.domain.Specification;

import java.util.Locale;

/**
 * Building blocks for the wallet history query. Using Specifications (instead of one JPQL
 * string full of {@code :param IS NULL OR ...}) keeps each filter independent and avoids
 * PostgreSQL's "could not determine data type of parameter" errors for null parameters.
 */
public final class TransactionSpecifications {

    private static final char LIKE_ESCAPE = '\\';

    private TransactionSpecifications() {
    }

    /**
     * Same visibility rule as {@link TransactionRepository#findByWalletId}: the wallet sees
     * everything it sent, and what it received except FAILED attempts (legacy rows: the
     * recipient of a transfer that never happened must not see it, nor the reason it was rejected).
     */
    public static Specification<Transaction> visibleInHistoryOf(String walletId) {
        return (root, query, cb) -> cb.or(
                cb.equal(root.get("sourceWallet").get("id"), walletId),
                cb.and(
                        cb.equal(root.get("destinationWallet").get("id"), walletId),
                        cb.notEqual(root.get("status"), TransactionStatus.FAILED)));
    }

    public static Specification<Transaction> matching(TransactionFilter filter) {
        Specification<Transaction> spec = (root, query, cb) -> cb.conjunction();
        if (filter.type() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("type"), filter.type()));
        }
        if (filter.status() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), filter.status()));
        }
        if (filter.from() != null) {
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("createdAt"), filter.from()));
        }
        if (filter.to() != null) {
            spec = spec.and((root, query, cb) -> cb.lessThan(root.get("createdAt"), filter.to()));
        }
        if (filter.search() != null) {
            String pattern = "%" + escapeLike(filter.search().toLowerCase(Locale.ROOT)) + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("transactionId")), pattern, LIKE_ESCAPE),
                    cb.like(cb.lower(root.get("description")), pattern, LIKE_ESCAPE)));
        }
        return spec;
    }

    /** Makes %, _ and the escape character itself match literally. */
    static String escapeLike(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
