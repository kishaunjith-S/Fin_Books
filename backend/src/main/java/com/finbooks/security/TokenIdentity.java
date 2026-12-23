package com.finbooks.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.user.CurrentUserProvider;

/**
 * Who is calling and for which organization, read from their access token: "sub" is the user,
 * "org" the organization. Spring Security checked the token (signature, expiry) and the
 * membership (MembershipCheck) before the request reached any controller,
 * so both can be trusted. Nothing from the request body or URL is used.
 */
@Component
public class TokenIdentity implements CurrentOrganizationProvider, CurrentUserProvider {

    @Override
    public Long getCurrentOrganizationId() {
        return token().getToken().<Number>getClaim(TokenService.ORGANIZATION_CLAIM).longValue();
    }

    @Override
    public Long getCurrentUserId() {
        return Long.valueOf(token().getToken().getSubject());
    }

    private static JwtAuthenticationToken token() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken token) {
            return token;
        }
        // Only reachable if a public URL called a service that needs a logged-in user: a bug, so fail loudly.
        throw new IllegalStateException("No logged-in user for this request");
    }
}
