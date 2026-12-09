package com.finpay.validation;

import com.finpay.util.ValidationUtil;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class CpfCnpjValidator implements ConstraintValidator<CpfCnpj, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        // Optional field: presence is enforced elsewhere (@NotBlank), format by @Pattern.
        return value == null || ValidationUtil.isValidCpfOrCnpj(value);
    }
}
