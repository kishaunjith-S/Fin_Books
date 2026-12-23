package com.finbooks.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import com.finbooks.organization.CurrentOrganizationProvider;

/**
 * The organization of the logged-in user, read from the "org" claim of their access token.
 * The token was checked (signature, expiry) by Spring Security before the request reached
 * any controller, so the claim can be trusted. Nothing from the request body or URL is used.
 */
@Component
public class TokenOrganizationProvider implements CurrentOrganizationProvider {

    @Override
    public Long getCurrentOrganizationId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken token
                && token.getToken().getClaim(TokenService.ORGANIZATION_CLAIM) instanceof Number organizationId) {
            return organizationId.longValue();
        }
        // Only reachable if a public URL called a service that needs an organization: a bug, so fail loudly.
        throw new IllegalStateException("No logged-in organization for this request");
    }
}
