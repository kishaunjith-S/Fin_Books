package com.finbooks.organization;

import java.time.Instant;

/** What GET/PUT /api/organization return. Built from the entity, never the entity itself. */
public record OrganizationResponse(
        Long id,
        String name,
        String gstin,
        String stateCode,
        String currencyCode,
        Instant createdAt,
        Instant updatedAt) {

    public static OrganizationResponse from(Organization organization) {
        return new OrganizationResponse(
                organization.getId(),
                organization.getName(),
                organization.getGstin(),
                organization.getStateCode(),
                organization.getCurrencyCode(),
                organization.getCreatedAt(),
                organization.getUpdatedAt());
    }
}
