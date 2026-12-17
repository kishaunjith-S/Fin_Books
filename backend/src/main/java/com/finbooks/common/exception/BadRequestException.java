package com.finbooks.common.exception;

/**
 * Thrown when a request is malformed in a way annotations cannot express,
 * for example sorting by a field that does not exist. Becomes HTTP 400.
 */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
