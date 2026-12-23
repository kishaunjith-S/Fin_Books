package com.finbooks.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.finbooks.common.payment.PaymentMode;

/** One payment with its split (GET /api/payments/{id}, POST /api/payments). */
public record PaymentResponse(
        Long id,
        Long customerId,
        String customerName,
        LocalDate paymentDate,
        BigDecimal amount,
        PaymentMode mode,
        String reference,
        String notes,
        List<Allocation> allocations,
        Instant createdAt) {

    /** One share, with enough of its invoice to show it without another request. */
    public record Allocation(
            Long invoiceId,
            String invoiceNumber,
            LocalDate invoiceDate,
            BigDecimal invoiceTotal,
            BigDecimal amount) {
    }

    public static PaymentResponse from(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getCustomer().getId(),
                payment.getCustomer().getDisplayName(),
                payment.getPaymentDate(),
                payment.getAmount(),
                payment.getMode(),
                payment.getReference(),
                payment.getNotes(),
                payment.getAllocations().stream()
                        .map(a -> new Allocation(
                                a.getInvoice().getId(),
                                a.getInvoice().getInvoiceNumber(),
                                a.getInvoice().getInvoiceDate(),
                                a.getInvoice().getTotal(),
                                a.getAmount()))
                        .toList(),
                payment.getCreatedAt());
    }
}
