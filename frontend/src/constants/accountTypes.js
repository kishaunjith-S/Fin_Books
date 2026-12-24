// The five kinds of account, in the order a chart of accounts lists them.
export const ACCOUNT_TYPES = [
  { value: 'ASSET', label: 'Assets', one: 'Asset', hint: 'what the business has: cash, bank, equipment' },
  { value: 'LIABILITY', label: 'Liabilities', one: 'Liability', hint: 'what it owes: loans, GST' },
  { value: 'EQUITY', label: 'Equity', one: 'Equity', hint: 'what the owners put in' },
  { value: 'INCOME', label: 'Income', one: 'Income', hint: 'what it earns: sales, interest' },
  { value: 'EXPENSE', label: 'Expenses', one: 'Expense', hint: 'what it spends' },
]

/** System accounts and expense-category accounts belong to the app: no editing by hand. */
export function isAppAccount(account) {
  return Boolean(account.systemKey || account.expenseCategoryId)
}

/**
 * Where a ledger line came from, and the page that shows it. A reversed payment or expense
 * no longer exists, so it gets no link; a voided invoice still does.
 */
export function sourceLink(line) {
  if (line.kind === 'MANUAL' || line.kind === 'MANUAL_REVERSED') return `/journals/${line.entryId}`
  if (line.kind.startsWith('INVOICE_')) return `/invoices/${line.sourceId}`
  if (line.kind === 'PAYMENT_RECEIVED' && !line.reversed) return `/payments/${line.sourceId}`
  if (line.kind === 'EXPENSE_RECORDED' && !line.reversed) return `/expenses/${line.sourceId}`
  return null
}
