package com.finbooks.security;

import com.finbooks.user.OrganizationMember;
import com.finbooks.user.Role;

/** One organization the logged-in user belongs to: GET /api/auth/organizations. */
public record MyOrganizationResponse(Long organizationId, String name, Role role) {

    static MyOrganizationResponse from(OrganizationMember member) {
        return new MyOrganizationResponse(member.getOrganization().getId(), member.getOrganization().getName(),
                member.getRole());
    }
}
