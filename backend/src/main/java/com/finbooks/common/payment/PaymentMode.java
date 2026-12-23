package com.finbooks.common.payment;

/** How money was paid: payments received (V10 ck_payments_mode) and expenses (V11 ck_expenses_mode). Stored as text. */
public enum PaymentMode {
    CASH,
    BANK_TRANSFER,
    UPI,
    CHEQUE,
    CARD
}
