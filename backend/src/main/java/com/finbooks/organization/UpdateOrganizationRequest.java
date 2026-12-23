package com.finbooks.organization;

import com.finbooks.common.validation.GstRegistration;
import com.finbooks.common.validation.GstinMatchesState;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of PUT /api/organization. Only the editable fields: id, currency and
 * timestamps cannot be sent, so they cannot be changed through the API.
 */
@GstinMatchesState
public record UpdateOrganizationRequest(

        @NotBlank
        @Size(max = 150)
        String name,

        // Optional. Empty means "not GST-registered". Letters may be lower case;
        // the service upper-cases them before saving.
        @Pattern(
                regexp = "^$|^(?i)[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$",
                message = "must be a valid 15-character GSTIN")
        String gstin,

        @NotBlank
        @Pattern(regexp = "^[0-9]{2}$", message = "must be a 2-digit GST state code")
        String stateCode) implements GstRegistration {
}
