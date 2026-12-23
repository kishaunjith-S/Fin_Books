package com.finbooks.payment;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.finbooks.common.payment.PaymentMode;

/** A payment as seen from one invoice: when, how, and how much of it went to that invoice. */
public record InvoicePaymentResponse(
        Long paymentId,
        LocalDate paymentDate,
        PaymentMode mode,
        String reference,
        BigDecimal amountApplied) {

    static InvoicePaymentResponse from(PaymentAllocation allocation) {
        Payment payment = allocation.getPayment();
        return new InvoicePaymentResponse(
                payment.getId(), payment.getPaymentDate(), payment.getMode(), payment.getReference(),
                allocation.getAmount());
    }
}
