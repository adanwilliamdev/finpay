package com.finpay.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** Pure time arithmetic: no Spring context, no database, no dependence on the machine's time zone. */
class ReversalWindowTest {

    private static final Instant CREATED = Instant.parse("2026-12-09T12:00:00Z");

    @Test
    void insideTheWindowIsAllowed() {
        assertThat(TransactionService.isWithinReversalWindow(CREATED, CREATED.plusSeconds(29 * 60), 30)).isTrue();
    }

    @Test
    void exactlyAtTheDeadlineIsStillAllowed() {
        assertThat(TransactionService.isWithinReversalWindow(CREATED, CREATED.plusSeconds(30 * 60), 30)).isTrue();
    }

    @Test
    void oneInstantAfterTheDeadlineIsRejected() {
        assertThat(TransactionService.isWithinReversalWindow(CREATED, CREATED.plusSeconds(30 * 60).plusNanos(1), 30))
                .isFalse();
    }
}
