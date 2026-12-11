package com.finpay.exception;

/** The refresh token is missing, unknown, expired, already used or belongs to an unusable account. */
public class InvalidRefreshTokenException extends RuntimeException {

    public InvalidRefreshTokenException() {
        super("Invalid or expired refresh token");
    }
}
