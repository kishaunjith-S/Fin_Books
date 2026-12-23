package com.finbooks.payment;

/** How the customer paid. Stored as text (V10 check ck_payments_mode). */
public enum PaymentMode {
    CASH,
    BANK_TRANSFER,
    UPI,
    CHEQUE,
    CARD
}
