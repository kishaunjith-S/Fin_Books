package com.finbooks.payment;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.finbooks.common.payment.PaymentMode;

/** One row of the payment list (no split: see InvoiceSummaryResponse for why). */
public record PaymentSummaryResponse(
        Long id,
        LocalDate paymentDate,
        Long customerId,
        String customerName,
        PaymentMode mode,
        String reference,
        BigDecimal amount) {

    public static PaymentSummaryResponse from(Payment payment) {
        return new PaymentSummaryResponse(
                payment.getId(),
                payment.getPaymentDate(),
                payment.getCustomer().getId(),
                payment.getCustomer().getDisplayName(),
                payment.getMode(),
                payment.getReference(),
                payment.getAmount());
    }
}
