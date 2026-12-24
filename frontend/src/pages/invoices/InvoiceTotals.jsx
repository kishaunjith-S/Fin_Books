import { formatRupees } from '../../utils/money'

/**
 * Subtotal, tax and total. Shows CGST + SGST (same state) or IGST (another state), as the
 * backend decided; a tax row with nothing in it is left out.
 */
export default function InvoiceTotals({ invoice, stale = false }) {
  const intraState = Number(invoice.cgstAmount) > 0 || Number(invoice.sgstAmount) > 0
  const rows = [
    ['Subtotal', invoice.subtotal],
    ...(intraState
      ? [['CGST', invoice.cgstAmount], ['SGST', invoice.sgstAmount]]
      : Number(invoice.igstAmount) > 0 ? [['IGST', invoice.igstAmount]] : []),
  ]

  return (
    <dl aria-label="Totals" aria-busy={stale} className={`w-full space-y-1 text-sm sm:w-72 ${stale ? 'opacity-50' : ''}`}>
      {rows.map(([label, amount]) => (
        <div key={label} className="flex justify-between">
          <dt className="text-slate-600">{label}</dt>
          <dd className="tabular-nums">{formatRupees(amount)}</dd>
        </div>
      ))}
      <div className="flex justify-between border-t border-slate-200 pt-2 text-base font-semibold">
        <dt>Total</dt>
        <dd className="tabular-nums">{formatRupees(invoice.total)}</dd>
      </div>
      {/* Once money has come in, show what is still owed. */}
      {Number(invoice.amountPaid) > 0 && (
        <>
          <div className="flex justify-between">
            <dt className="text-slate-600">Amount paid</dt>
            <dd className="tabular-nums">{formatRupees(invoice.amountPaid)}</dd>
          </div>
          <div className="flex justify-between font-semibold">
            <dt>Balance due</dt>
            <dd className="tabular-nums">{formatRupees(invoice.balanceDue)}</dd>
          </div>
        </>
      )}
    </dl>
  )
}
