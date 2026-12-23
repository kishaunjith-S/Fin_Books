package com.finbooks.team;

import com.finbooks.user.Role;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body of POST /api/team/invitations. */
public record InvitationRequest(

        @NotBlank
        @Email
        @Size(max = 254)
        String email,

        @NotNull
        Role role) {
}
