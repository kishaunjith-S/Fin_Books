package com.finbooks.team;

import java.time.Instant;

import com.finbooks.user.Role;

/**
 * An open invitation. token is only filled when a link has just been made (create or new link):
 * it is never stored, so it cannot be shown again later.
 */
public record InvitationResponse(
        Long id, String email, Role role, String invitedBy, Instant createdAt, Instant expiresAt, boolean expired,
        String token) {

    static InvitationResponse from(OrganizationInvitation invitation, Instant now, String token) {
        return new InvitationResponse(invitation.getId(), invitation.getEmail(), invitation.getRole(),
                invitation.getInvitedBy() == null ? null : invitation.getInvitedBy().getFullName(),
                invitation.getCreatedAt(), invitation.getExpiresAt(), invitation.isExpired(now), token);
    }
}
