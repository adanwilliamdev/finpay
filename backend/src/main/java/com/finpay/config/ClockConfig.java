package com.finpay.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Single time source for the application. Services take a {@link Clock} instead of calling
 * {@code now()} directly so time-dependent rules (e.g. the reversal window) can be tested with a
 * fixed or mutable clock.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
