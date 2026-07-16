package com.pulsepay.exception;

/**
 * Thrown when an Idempotency-Key is reused with a different request body,
 * which almost always indicates a client bug.
 */
public class IdempotencyConflictException extends RuntimeException {
    public IdempotencyConflictException(String message) {
        super(message);
    }
}
