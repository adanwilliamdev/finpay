package com.finpay.exception;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Client mistakes must map to 4xx; they used to surface as HTTP 500. No Spring context needed. */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final WebRequest request = new ServletWebRequest(new MockHttpServletRequest("POST", "/api/test"));

    @Test
    void disabledAccountIs403NotAServerError() {
        ResponseEntity<?> response = handler.handleAccountStatusException(new DisabledException("disabled"), request);
        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
    }

    @Test
    void lockedAccountIs403NotAServerError() {
        ResponseEntity<?> response = handler.handleAccountStatusException(new LockedException("locked"), request);
        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
    }

    @Test
    void uniqueConstraintRaceIs409AndDoesNotLeakSql() {
        ResponseEntity<GlobalExceptionHandler.ErrorResponse> response = handler.handleDataIntegrityViolation(
                new DataIntegrityViolationException("duplicate key value violates unique constraint \"users_email_key\""),
                request);
        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertFalse(response.getBody().message().contains("users_email_key"));
    }

    @Test
    void malformedJsonIs400() {
        HttpInputMessage input = new MockHttpInputMessage(new byte[0]);
        ResponseEntity<?> response = handler.handleMalformedRequest(
                new HttpMessageNotReadableException("bad json", input), request);
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    @Test
    void wrongHttpVerbIs405() {
        ResponseEntity<?> response = handler.handleMethodNotSupported(
                new HttpRequestMethodNotSupportedException("GET"), request);
        assertEquals(HttpStatus.METHOD_NOT_ALLOWED, response.getStatusCode());
    }

    @Test
    void unknownRouteIs404NotAServerError() {
        ResponseEntity<?> response = handler.handleGlobalException(
                new NoResourceFoundException(HttpMethod.GET, "does-not-exist"), request);
        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
    }

    @Test
    void unexpectedFailureStillIs500() {
        ResponseEntity<?> response = handler.handleGlobalException(new RuntimeException("boom"), request);
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
    }

    @Test
    void concurrentUpdateConflictIs409() {
        ResponseEntity<?> response = handler.handleConcurrencyFailure(
                new OptimisticLockingFailureException("stale version"), request);
        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
    }

    @Test
    void accountLockoutIs429WithRetryAfter() {
        ResponseEntity<GlobalExceptionHandler.ErrorResponse> response = handler.handleAccountTemporarilyLocked(
                new AccountTemporarilyLockedException(42), request);
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, response.getStatusCode());
        assertEquals("42", response.getHeaders().getFirst("Retry-After"));
        assertEquals(true, response.getBody().message().contains("42 seconds"));
    }
}
