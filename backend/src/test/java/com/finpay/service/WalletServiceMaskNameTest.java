package com.finpay.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WalletServiceMaskNameTest {

    @Test
    void keepsOnlyTheFirstNameAndInitials() {
        assertThat(WalletService.maskName("Maria da Silva")).isEqualTo("Maria d. S.");
        assertThat(WalletService.maskName("  Ana  ")).isEqualTo("Ana");
    }
}
