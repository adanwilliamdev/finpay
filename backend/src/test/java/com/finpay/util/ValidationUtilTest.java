package com.finpay.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ValidationUtilTest {

    @Test
    void acceptsValidCpf() {
        assertThat(ValidationUtil.isValidCpfOrCnpj("52998224725")).isTrue();
        assertThat(ValidationUtil.isValidCpfOrCnpj("00000000191")).isTrue(); // demo admin
    }

    @Test
    void rejectsCpfWithWrongCheckDigits() {
        assertThat(ValidationUtil.isValidCpfOrCnpj("52998224726")).isFalse();
        assertThat(ValidationUtil.isValidCpfOrCnpj("52998224715")).isFalse();
    }

    @Test
    void rejectsRepeatedDigitSequences() {
        assertThat(ValidationUtil.isValidCpfOrCnpj("11111111111")).isFalse();
        assertThat(ValidationUtil.isValidCpfOrCnpj("00000000000000")).isFalse();
    }

    @Test
    void acceptsValidCnpjAndRejectsWrongCheckDigits() {
        assertThat(ValidationUtil.isValidCpfOrCnpj("11222333000181")).isTrue();
        assertThat(ValidationUtil.isValidCpfOrCnpj("12345678000195")).isTrue();
        assertThat(ValidationUtil.isValidCpfOrCnpj("12345678000199")).isFalse();
    }

    @Test
    void rejectsMalformedInput() {
        assertThat(ValidationUtil.isValidCpfOrCnpj(null)).isFalse();
        assertThat(ValidationUtil.isValidCpfOrCnpj("")).isFalse();
        assertThat(ValidationUtil.isValidCpfOrCnpj("1234567")).isFalse();
        assertThat(ValidationUtil.isValidCpfOrCnpj("abcdefghijk")).isFalse();
        assertThat(ValidationUtil.isValidCpfOrCnpj("529.982.247-25")).isFalse(); // digits only
    }
}
