package com.finbooks.team;

import java.time.Instant;

import com.finbooks.user.Role;

/**
 * What the invite page shows before joining: GET /api/auth/invitations/{token}. Public, so it
 * holds only what the person with the link needs. accountExists tells the page whether to ask
 * for a new password or the existing one.
 */
public record InvitationDetails(String organizationName, String email, Role role, boolean accountExists,
        Instant expiresAt) {
}
