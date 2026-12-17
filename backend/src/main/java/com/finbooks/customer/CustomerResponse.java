package com.finbooks.customer;

import java.time.Instant;

/** What the customer endpoints return. organization is left out on purpose: it is always the caller's own. */
public record CustomerResponse(
        Long id,
        CustomerType customerType,
        String displayName,
        String companyName,
        String email,
        String phone,
        String gstin,
        String stateCode,
        String billingAddressLine1,
        String billingAddressLine2,
        String billingCity,
        String billingPostalCode,
        int paymentTermsDays,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static CustomerResponse from(Customer customer) {
        return new CustomerResponse(
                customer.getId(),
                customer.getCustomerType(),
                customer.getDisplayName(),
                customer.getCompanyName(),
                customer.getEmail(),
                customer.getPhone(),
                customer.getGstin(),
                customer.getStateCode(),
                customer.getBillingAddressLine1(),
                customer.getBillingAddressLine2(),
                customer.getBillingCity(),
                customer.getBillingPostalCode(),
                customer.getPaymentTermsDays(),
                customer.isActive(),
                customer.getCreatedAt(),
                customer.getUpdatedAt());
    }
}
