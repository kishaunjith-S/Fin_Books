package com.finbooks.vendor;

import java.time.Instant;

/** What the vendor endpoints return. The organization is left out: it is always the caller's own. */
public record VendorResponse(
        Long id,
        String displayName,
        String companyName,
        String contactPerson,
        String email,
        String phone,
        String gstin,
        String stateCode,
        String addressLine1,
        String addressLine2,
        String city,
        String postalCode,
        int paymentTermsDays,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static VendorResponse from(Vendor vendor) {
        return new VendorResponse(
                vendor.getId(),
                vendor.getDisplayName(),
                vendor.getCompanyName(),
                vendor.getContactPerson(),
                vendor.getEmail(),
                vendor.getPhone(),
                vendor.getGstin(),
                vendor.getStateCode(),
                vendor.getAddressLine1(),
                vendor.getAddressLine2(),
                vendor.getCity(),
                vendor.getPostalCode(),
                vendor.getPaymentTermsDays(),
                vendor.isActive(),
                vendor.getCreatedAt(),
                vendor.getUpdatedAt());
    }
}
