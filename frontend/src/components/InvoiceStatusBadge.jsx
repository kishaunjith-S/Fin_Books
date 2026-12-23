import { isOverdue, STATUS_LABELS } from '../pages/invoices/invoiceStatus'

const STYLES = {
  DRAFT: 'bg-slate-100 text-slate-600',
  ISSUED: 'bg-sky-50 text-sky-700',
  PARTIALLY_PAID: 'bg-amber-50 text-amber-700',
  PAID: 'bg-emerald-50 text-emerald-700',
  VOID: 'bg-slate-100 text-slate-500 line-through',
  OVERDUE: 'bg-red-50 text-red-700',
}

/** The invoice's status, or "Overdue" in red when it is unpaid past its due date. */
export default function InvoiceStatusBadge({ invoice }) {
  const key = isOverdue(invoice) ? 'OVERDUE' : invoice.status
  const label = key === 'OVERDUE' ? 'Overdue' : STATUS_LABELS[key]
  return <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${STYLES[key]}`}>{label}</span>
}
