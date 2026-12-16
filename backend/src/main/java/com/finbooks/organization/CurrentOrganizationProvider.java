package com.finbooks.organization;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Answers "which organization is this request for?"
 *
 * Today: always the default organization from application.properties.
 * Phase 7: the organization of the logged-in user, read from the JWT.
 * Every service asks this class, so only this class changes then.
 * The organization is never taken from the request body or URL.
 */
@Component
public class CurrentOrganizationProvider {

    private final Long defaultOrganizationId;

    public CurrentOrganizationProvider(
            @Value("${finbooks.default-organization-id}") Long defaultOrganizationId) {
        this.defaultOrganizationId = defaultOrganizationId;
    }

    public Long getCurrentOrganizationId() {
        return defaultOrganizationId;
    }
}
