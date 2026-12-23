package com.finbooks.security;

import com.finbooks.common.validation.GstRegistration;
import com.finbooks.common.validation.GstinMatchesState;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of POST /api/auth/signup: a new organization and its first user (an ADMIN). */
@GstinMatchesState
public record SignupRequest(

        @NotBlank
        @Size(max = 150)
        String organizationName,

        @NotBlank
        @Pattern(regexp = "^[0-9]{2}$", message = "must be a 2-digit GST state code")
        String stateCode,

        @Pattern(
                regexp = "^$|^(?i)[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$",
                message = "must be a valid 15-character GSTIN")
        String gstin,

        @NotBlank
        @Size(max = 100)
        String fullName,

        @NotBlank
        @Email
        @Size(max = 254)
        String email,

        // bcrypt only reads the first 72 bytes, so very long passwords are refused rather than cut.
        @NotBlank
        @Size(min = 12, max = 64, message = "must be 12 to 64 characters")
        String password) implements GstRegistration {

    /** Never print the password, even in logs or debugger views. */
    @Override
    public String toString() {
        return "SignupRequest[organizationName=" + organizationName + ", email=" + email + "]";
    }
}
