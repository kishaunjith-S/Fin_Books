package com.finbooks.security;

import java.util.List;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import com.finbooks.user.OrganizationMemberRepository;
import com.finbooks.user.Role;

/**
 * Runs on every request with a valid token, after its signature and expiry were checked.
 * Looks up the caller's CURRENT role in the token's organization, instead of trusting the role
 * written in the token (which could be up to 15 minutes old). So a removed member is refused
 * on their very next request, and a role change applies at once. Cost: one indexed query.
 *
 * The role becomes the authority "ROLE_ADMIN" etc., which SecurityConfig's rules check.
 * (Deliberately not a Spring Converter bean: those are also loaded into the web-layer tests,
 * which have no database.)
 */
@Component
public class MembershipCheck {

    private final OrganizationMemberRepository memberRepository;

    public MembershipCheck(OrganizationMemberRepository memberRepository) {
        this.memberRepository = memberRepository;
    }

    public AbstractAuthenticationToken authenticate(Jwt jwt) {
        Long userId = Long.valueOf(jwt.getSubject());
        Long organizationId = jwt.<Number>getClaim(TokenService.ORGANIZATION_CLAIM).longValue();

        // Thrown as an authentication failure, so the caller gets a 401 and logs in again.
        Role role = memberRepository.findActiveRole(userId, organizationId)
                .orElseThrow(() -> new InvalidBearerTokenException("No longer a member of this organization"));

        return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role.name())),
                jwt.getSubject());
    }
}
