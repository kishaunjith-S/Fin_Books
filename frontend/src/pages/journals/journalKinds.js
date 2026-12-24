// How each kind of journal entry is named on screen, and the record behind it.
export const ENTRY_KIND_LABELS = {
  INVOICE_ISSUED: 'Invoice issued',
  INVOICE_VOIDED: 'Invoice voided',
  PAYMENT_RECEIVED: 'Payment received',
  PAYMENT_DELETED: 'Payment deleted',
  EXPENSE_RECORDED: 'Expense recorded',
  EXPENSE_REVERSED: 'Expense reversed',
  MANUAL: 'Manual journal',
  MANUAL_REVERSED: 'Reversal',
}

/** Rupee strings to whole paise, so totals are added without floating-point error. */
export function toPaise(value) {
  if (value === '' || value === null || value === undefined) return 0
  const number = Number(value)
  return Number.isFinite(number) ? Math.round(number * 100) : NaN
}
