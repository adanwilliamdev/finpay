package com.finpay.dto;

import com.finpay.dto.request.DepositRequest;
import com.finpay.dto.request.RegisterRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class RequestValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private DepositRequest deposit(String amount) {
        return DepositRequest.builder().walletId("w-1").amount(new BigDecimal(amount)).build();
    }

    @Test
    void amountWithTwoDecimalsIsValid() {
        assertThat(validator.validate(deposit("10.99"))).isEmpty();
        assertThat(validator.validate(deposit("10"))).isEmpty();
    }

    @Test
    void amountWithMoreThanTwoDecimalsIsRejectedInsteadOfBeingRoundedByTheDatabase() {
        assertThat(validator.validate(deposit("10.999"))).hasSize(1);
    }

    @Test
    void halfCentAmountIsRejectedNotRounded() {
        assertThat(validator.validate(deposit("10.005"))).hasSize(1);
    }

    @Test
    void amountBeyondTheColumnPrecisionIsRejected() {
        assertThat(validator.validate(deposit("123456789012345678.00"))).hasSize(1);
    }

    private RegisterRequest register(String document) {
        return RegisterRequest.builder().fullName("Test User").email("t@example.com")
                .password("Str0ng@Pass").documentNumber(document).build();
    }

    @Test
    void documentIsOptionalButMustHaveValidCheckDigitsWhenPresent() {
        assertThat(validator.validate(register(null))).isEmpty();
        assertThat(validator.validate(register("52998224725"))).isEmpty();
        assertThat(validator.validate(register("52998224726"))).isNotEmpty();
        assertThat(validator.validate(register("11111111111"))).isNotEmpty();
    }
}
