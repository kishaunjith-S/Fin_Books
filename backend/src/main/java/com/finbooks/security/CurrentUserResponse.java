package com.finbooks.security;

import com.finbooks.user.OrganizationMember;
import com.finbooks.user.Role;

/** Who is logged in, and where: GET /api/auth/me, and part of every login reply. */
public record CurrentUserResponse(
        Long userId,
        String email,
        String fullName,
        Long organizationId,
        String organizationName,
        Role role) {

    static CurrentUserResponse from(OrganizationMember member) {
        return new CurrentUserResponse(
                member.getUser().getId(),
                member.getUser().getEmail(),
                member.getUser().getFullName(),
                member.getOrganization().getId(),
                member.getOrganization().getName(),
                member.getRole());
    }
}
