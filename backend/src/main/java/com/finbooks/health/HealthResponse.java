package com.finbooks.health;

import java.time.Instant;

/**
 * The JSON body returned by GET /api/health.
 *
 * A record is an immutable data carrier: Java generates the constructor,
 * accessor methods, equals(), hashCode() and toString() for us.
 */
public record HealthResponse(String status, String application, Instant timestamp) {
}
