package com.finbooks.security;

import jakarta.validation.constraints.NotNull;

/** Body of POST /api/auth/switch-organization. */
public record SwitchOrganizationRequest(@NotNull Long organizationId) {
}
