package com.finbooks.common.exception;

/** Thrown when the caller is not who they claim, or their session has ended. Mapped to HTTP 401. */
public class UnauthorizedException extends RuntimeException {

    public UnauthorizedException(String message) {
        super(message);
    }
}
