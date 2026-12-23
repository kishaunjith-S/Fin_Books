package com.finbooks.invoice;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One row of the invoice list. No lines: loading the lines of 20 invoices would run
 * 20 extra queries (the "N+1 problem") for data the list never shows.
 */
public record InvoiceSummaryResponse(
        Long id,
        String invoiceNumber,
        InvoiceStatus status,
        LocalDate invoiceDate,
        LocalDate dueDate,
        Long customerId,
        String customerName,
        BigDecimal total,
        BigDecimal amountPaid,
        BigDecimal balanceDue) {

    public static InvoiceSummaryResponse from(Invoice invoice) {
        return new InvoiceSummaryResponse(
                invoice.getId(),
                invoice.getInvoiceNumber(),
                invoice.getStatus(),
                invoice.getInvoiceDate(),
                invoice.getDueDate(),
                invoice.getCustomer().getId(),
                invoice.getCustomerName(),
                invoice.getTotal(),
                invoice.getAmountPaid(),
                invoice.getBalanceDue());
    }
}
