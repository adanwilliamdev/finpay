package com.finpay.util;

/**
 * Validation helpers that Bean Validation's built-in constraints cannot express.
 * Pure functions, no Spring dependency.
 */
public final class ValidationUtil {

    private static final int[] CNPJ_WEIGHTS_FIRST = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
    private static final int[] CNPJ_WEIGHTS_SECOND = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};

    private ValidationUtil() {
    }

    /** True for a well-formed CPF (11 digits) or CNPJ (14 digits) with correct check digits. */
    public static boolean isValidCpfOrCnpj(String document) {
        if (document == null) {
            return false;
        }
        return switch (document.length()) {
            case 11 -> isValidCpf(document);
            case 14 -> isValidCnpj(document);
            default -> false;
        };
    }

    /** Digits only (no punctuation). Rejects sequences like 111.111.111-11. */
    public static boolean isValidCpf(String cpf) {
        if (!isDigits(cpf, 11) || allSameDigit(cpf)) {
            return false;
        }
        int first = cpfCheckDigit(cpf, 9);
        int second = cpfCheckDigit(cpf, 10);
        return first == digit(cpf, 9) && second == digit(cpf, 10);
    }

    /** Digits only (no punctuation). Rejects sequences like 00000000000000. */
    public static boolean isValidCnpj(String cnpj) {
        if (!isDigits(cnpj, 14) || allSameDigit(cnpj)) {
            return false;
        }
        int first = cnpjCheckDigit(cnpj, CNPJ_WEIGHTS_FIRST);
        int second = cnpjCheckDigit(cnpj, CNPJ_WEIGHTS_SECOND);
        return first == digit(cnpj, 12) && second == digit(cnpj, 13);
    }

    private static int cpfCheckDigit(String cpf, int length) {
        int sum = 0;
        for (int i = 0; i < length; i++) {
            sum += digit(cpf, i) * (length + 1 - i);
        }
        int remainder = (sum * 10) % 11;
        return remainder == 10 ? 0 : remainder;
    }

    private static int cnpjCheckDigit(String cnpj, int[] weights) {
        int sum = 0;
        for (int i = 0; i < weights.length; i++) {
            sum += digit(cnpj, i) * weights[i];
        }
        int remainder = sum % 11;
        return remainder < 2 ? 0 : 11 - remainder;
    }

    private static int digit(String value, int index) {
        return value.charAt(index) - '0';
    }

    private static boolean isDigits(String value, int length) {
        if (value == null || value.length() != length) {
            return false;
        }
        for (int i = 0; i < length; i++) {
            char c = value.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    private static boolean allSameDigit(String value) {
        char first = value.charAt(0);
        for (int i = 1; i < value.length(); i++) {
            if (value.charAt(i) != first) {
                return false;
            }
        }
        return true;
    }
}
