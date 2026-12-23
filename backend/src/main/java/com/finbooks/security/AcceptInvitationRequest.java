package com.finbooks.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/auth/invitations/{token}/accept. For a new account: fullName and a new
 * password (12 to 64 characters, checked by AuthService). For an existing account: only its
 * current password, which proves the invitation is being used by that account's owner.
 */
public record AcceptInvitationRequest(

        @Size(max = 100)
        String fullName,

        @NotBlank
        @Size(max = 64)
        String password) {

    @Override
    public String toString() {
        return "AcceptInvitationRequest[fullName=" + fullName + "]";
    }
}
