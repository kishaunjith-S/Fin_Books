package com.finbooks.audit;

import java.time.Instant;

/** One row of the activity page. userName is null for a user who was deleted since. */
public record AuditEventResponse(
        Long id,
        Instant createdAt,
        String userName,
        AuditAction action,
        AuditEntity entityType,
        Long entityId,
        String summary) {
}
