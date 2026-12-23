package com.finbooks.team;

import com.finbooks.user.Role;

import jakarta.validation.constraints.NotNull;

/** Body of PUT /api/team/members/{id}/role. */
public record RoleChangeRequest(@NotNull Role role) {
}
