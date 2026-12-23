import { todayIso } from '../../utils/dates'

export const STATUS_LABELS = {
  DRAFT: 'Draft',
  ISSUED: 'Issued',
  PARTIALLY_PAID: 'Partially paid',
  PAID: 'Paid',
  VOID: 'Void',
}

/**
 * Overdue is not stored in the database: it changes every midnight on its own, so it is
 * worked out when shown. An invoice is overdue while money is still owed after its due date.
 * ISO dates compare correctly as text ("2026-12-01" < "2026-12-23").
 */
export function isOverdue(invoice, today = todayIso()) {
  const stillOwed = invoice.status === 'ISSUED' || invoice.status === 'PARTIALLY_PAID'
  return stillOwed && invoice.dueDate < today
}
