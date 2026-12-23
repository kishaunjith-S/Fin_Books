// The five kinds of account, in the order a chart of accounts lists them.
export const ACCOUNT_TYPES = [
  { value: 'ASSET', label: 'Assets' },
  { value: 'LIABILITY', label: 'Liabilities' },
  { value: 'EQUITY', label: 'Equity' },
  { value: 'INCOME', label: 'Income' },
  { value: 'EXPENSE', label: 'Expenses' },
]

/**
 * Where a ledger line came from, and the page that shows it. A reversed payment or expense
 * no longer exists, so it gets no link; a voided invoice still does.
 */
export function sourceLink(line) {
  if (line.kind.startsWith('INVOICE_')) return `/invoices/${line.sourceId}`
  if (line.kind === 'PAYMENT_RECEIVED' && !line.reversed) return `/payments/${line.sourceId}`
  if (line.kind === 'EXPENSE_RECORDED' && !line.reversed) return `/expenses/${line.sourceId}`
  return null
}
