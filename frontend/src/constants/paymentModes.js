/** How a customer can pay (the backend's PaymentMode). */
export const PAYMENT_MODES = [
  ['BANK_TRANSFER', 'Bank transfer'],
  ['UPI', 'UPI'],
  ['CASH', 'Cash'],
  ['CHEQUE', 'Cheque'],
  ['CARD', 'Card'],
]

export const PAYMENT_MODE_LABELS = Object.fromEntries(PAYMENT_MODES)
