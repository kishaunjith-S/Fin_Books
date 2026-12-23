package com.finbooks.customer;

import com.finbooks.common.validation.GstRegistration;
import com.finbooks.common.validation.GstinMatchesState;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/customers and PUT /api/customers/{id}.
 * Optional text fields may be empty; the service stores empty text as NULL.
 */
@GstinMatchesState
public record CustomerRequest(

        @NotNull
        CustomerType customerType,

        @NotBlank
        @Size(max = 150)
        String displayName,

        @Size(max = 150)
        String companyName,

        @Email
        @Size(max = 254)
        String email,

        @Pattern(regexp = "^$|^[0-9+()\\- ]{7,20}$",
                message = "must be 7-20 characters: digits, spaces, +, -, ( )")
        String phone,

        @Pattern(
                regexp = "^$|^(?i)[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$",
                message = "must be a valid 15-character GSTIN")
        String gstin,

        @NotBlank
        @Pattern(regexp = "^[0-9]{2}$", message = "must be a 2-digit GST state code")
        String stateCode,

        @Size(max = 200)
        String billingAddressLine1,

        @Size(max = 200)
        String billingAddressLine2,

        @Size(max = 100)
        String billingCity,

        @Pattern(regexp = "^$|^[0-9]{6}$", message = "must be a 6-digit PIN code")
        String billingPostalCode,

        @NotNull
        @Min(0)
        @Max(365)
        Integer paymentTermsDays) implements GstRegistration {
}
