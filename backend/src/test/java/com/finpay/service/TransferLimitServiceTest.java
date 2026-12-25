package com.finpay.service;

import org.junit.jupiter.api.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class TransferLimitServiceTest {

    private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");

    private static ZonedDateTime at(int day, int hour) {
        return ZonedDateTime.of(2026, 12, day, hour, 0, 0, 0, ZONE);
    }

    @Test
    void theNightRunsFromEightInTheEveningToSixInTheMorning() {
        assertThat(TransferLimitService.isNight(at(10, 20).toLocalTime())).isTrue();
        assertThat(TransferLimitService.isNight(at(10, 5).toLocalTime())).isTrue();
        assertThat(TransferLimitService.isNight(at(10, 6).toLocalTime())).isFalse();
    }

    @Test
    void theAccumulatedPeriodCrossesMidnight() {
        assertThat(TransferLimitService.periodStart(at(11, 2))).isEqualTo(at(10, 20));
        assertThat(TransferLimitService.periodStart(at(10, 23))).isEqualTo(at(10, 20));
        assertThat(TransferLimitService.periodStart(at(10, 15))).isEqualTo(at(10, 0));
    }
}
