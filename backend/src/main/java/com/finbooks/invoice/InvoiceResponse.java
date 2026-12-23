package com.finbooks.invoice;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** One invoice with its lines (GET /api/invoices/{id}, create, update). */
public record InvoiceResponse(
        Long id,
        String invoiceNumber,
        InvoiceStatus status,
        LocalDate invoiceDate,
        LocalDate dueDate,
        Long customerId,
        String customerName,
        String customerGstin,
        String billingAddressLine1,
        String billingAddressLine2,
        String billingCity,
        String billingPostalCode,
        String organizationName,
        String organizationGstin,
        String organizationStateCode,
        String placeOfSupply,
        BigDecimal subtotal,
        BigDecimal cgstAmount,
        BigDecimal sgstAmount,
        BigDecimal igstAmount,
        BigDecimal total,
        BigDecimal amountPaid,
        BigDecimal balanceDue,
        String notes,
        List<InvoiceLineResponse> lines,
        Instant issuedAt,
        Instant voidedAt,
        Instant createdAt,
        Instant updatedAt) {

    public static InvoiceResponse from(Invoice invoice) {
        return new InvoiceResponse(
                invoice.getId(),
                invoice.getInvoiceNumber(),
                invoice.getStatus(),
                invoice.getInvoiceDate(),
                invoice.getDueDate(),
                invoice.getCustomer().getId(),
                invoice.getCustomerName(),
                invoice.getCustomerGstin(),
                invoice.getBillingAddressLine1(),
                invoice.getBillingAddressLine2(),
                invoice.getBillingCity(),
                invoice.getBillingPostalCode(),
                invoice.getOrganizationName(),
                invoice.getOrganizationGstin(),
                invoice.getOrganizationStateCode(),
                invoice.getPlaceOfSupply(),
                invoice.getSubtotal(),
                invoice.getCgstAmount(),
                invoice.getSgstAmount(),
                invoice.getIgstAmount(),
                invoice.getTotal(),
                invoice.getAmountPaid(),
                invoice.getBalanceDue(),
                invoice.getNotes(),
                invoice.getLines().stream().map(InvoiceLineResponse::from).toList(),
                invoice.getIssuedAt(),
                invoice.getVoidedAt(),
                invoice.getCreatedAt(),
                invoice.getUpdatedAt());
    }
}
