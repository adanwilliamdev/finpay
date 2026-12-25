package com.finpay.service;

import com.finpay.repository.TransactionRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Per-transfer and accumulated limits, with a stricter pair at night. Must be called while the
 * source wallet row is locked, so concurrent transfers cannot both fit under the same total.
 */
@Service
public class TransferLimitService {

    private static final LocalTime NIGHT_START = LocalTime.of(20, 0);
    private static final LocalTime NIGHT_END = LocalTime.of(6, 0);

    public record Limits(boolean night, BigDecimal perTransfer, BigDecimal total, BigDecimal used) {
    }

    private final TransactionRepository transactions;
    private final Clock clock;
    private final ZoneId zone;
    private final BigDecimal dayPerTransfer;
    private final BigDecimal dayTotal;
    private final BigDecimal nightPerTransfer;
    private final BigDecimal nightTotal;

    public TransferLimitService(TransactionRepository transactions, Clock clock,
                                @Value("${finpay.limits.zone:America/Sao_Paulo}") String zone,
                                @Value("${finpay.limits.day.per-transfer:5000}") BigDecimal dayPerTransfer,
                                @Value("${finpay.limits.day.total:10000}") BigDecimal dayTotal,
                                @Value("${finpay.limits.night.per-transfer:1000}") BigDecimal nightPerTransfer,
                                @Value("${finpay.limits.night.total:1000}") BigDecimal nightTotal) {
        this.transactions = transactions;
        this.clock = clock;
        this.zone = ZoneId.of(zone);
        this.dayPerTransfer = dayPerTransfer;
        this.dayTotal = dayTotal;
        this.nightPerTransfer = nightPerTransfer;
        this.nightTotal = nightTotal;
    }

    /** The limits in force right now and how much of the total was already used. */
    public Limits current(String walletId) {
        ZonedDateTime now = ZonedDateTime.ofInstant(Instant.now(clock), zone);
        boolean night = isNight(now.toLocalTime());
        Instant since = periodStart(now).toInstant();
        return new Limits(night,
                night ? nightPerTransfer : dayPerTransfer,
                night ? nightTotal : dayTotal,
                transactions.sumSentSince(walletId, since));
    }

    /** @throws IllegalStateException (409) when the amount does not fit the limits. */
    public void check(String walletId, BigDecimal amount) {
        Limits limits = current(walletId);
        if (amount.compareTo(limits.perTransfer()) > 0) {
            throw new IllegalStateException("Valor acima do limite por transferência de R$ " + limits.perTransfer());
        }
        if (limits.used().add(amount).compareTo(limits.total()) > 0) {
            throw new IllegalStateException((limits.night() ? "Limite noturno" : "Limite diário")
                    + " de R$ " + limits.total() + " excedido");
        }
    }

    static boolean isNight(LocalTime time) {
        return !time.isBefore(NIGHT_START) || time.isBefore(NIGHT_END);
    }

    /** Night: since the last 20:00. Day: since midnight. */
    static ZonedDateTime periodStart(ZonedDateTime now) {
        if (!isNight(now.toLocalTime())) {
            return now.toLocalDate().atStartOfDay(now.getZone());
        }
        ZonedDateTime today = now.toLocalDate().atTime(NIGHT_START).atZone(now.getZone());
        return now.isBefore(today) ? today.minusDays(1) : today;
    }
}
