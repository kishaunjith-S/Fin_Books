package com.finbooks.common.exception;

/**
 * Thrown when a requested record does not exist (or does not belong to the
 * caller's organization). The global handler turns it into HTTP 404.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String resourceName, Object id) {
        super(resourceName + " with id " + id + " was not found");
    }
}
