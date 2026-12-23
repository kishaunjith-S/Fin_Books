package com.finbooks.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /api/auth/login. */
public record LoginRequest(

        @NotBlank
        @Size(max = 254)
        String email,

        @NotBlank
        @Size(max = 64)
        String password) {

    @Override
    public String toString() {
        return "LoginRequest[email=" + email + "]";
    }
}
