package com.finbooks.common.exception;

/**
 * Thrown when a request is valid but clashes with the current state of the data,
 * for example a duplicate customer email or paying a void invoice.
 * The global handler turns it into HTTP 409.
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
