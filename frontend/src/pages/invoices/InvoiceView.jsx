import { useEffect, useState } from 'react'
import { usePermissions } from '../../auth/authContext'
import { Link, useLocation } from 'react-router'
import { errorMessage } from '../../api/errors'
import { downloadInvoicePdf, voidInvoice } from '../../api/invoices'
import { listPaymentsForInvoice } from '../../api/payments'
import Alert from '../../components/Alert'
import InvoiceStatusBadge from '../../components/InvoiceStatusBadge'
import { GST_STATES } from '../../constants/gstStates'
import { PAYMENT_MODE_LABELS } from '../../constants/paymentModes'
import { formatDate } from '../../utils/dates'
import { formatRupees } from '../../utils/money'
import { saveFile } from '../../utils/saveFile'
import InvoiceTotals from './InvoiceTotals'

const stateName = (code) => {
  const state = GST_STATES.find((s) => s.code === code)
  return state ? `${state.code} – ${state.name}` : code
}

/**
 * An issued (or void) invoice, laid out as the document the customer receives.
 * Read-only: its actions are Record payment, Download PDF, Print and Void.
 * print: classes make it print cleanly on its own.
 */
export default function InvoiceView({ invoice, onChange }) {
  const { canEdit } = usePermissions()
  const flashMessage = useLocation().state?.message
  const [message, setMessage] = useState(flashMessage)
  const [error, setError] = useState(null)
  const [busy, setBusy] = useState(false)
  const [payments, setPayments] = useState([])

  // The payments this invoice received. Reloaded when the invoice changes (e.g. voided).
  useEffect(() => {
    let ignore = false
    listPaymentsForInvoice(invoice.id)
      .then((loaded) => {
        if (!ignore) setPayments(loaded)
      })
      .catch((err) => {
        if (!ignore) setError(errorMessage(err))
      })
    return () => {
      ignore = true
    }
  }, [invoice])

  const canReceivePayment = invoice.status === 'ISSUED' || invoice.status === 'PARTIALLY_PAID'

  // The backend sends either CGST + SGST or IGST, never both: show only the columns in use.
  const intraState = invoice.lines.some((line) => Number(line.cgstAmount) > 0)
  const interState = invoice.lines.some((line) => Number(line.igstAmount) > 0)

  async function handleDownload() {
    setBusy(true)
    setError(null)
    try {
      saveFile(await downloadInvoicePdf(invoice.id), `${invoice.invoiceNumber}.pdf`)
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  async function handleVoid() {
    const question = `Void invoice ${invoice.invoiceNumber}? It stays in your records with its number, `
      + 'but no longer counts as owed. This cannot be undone.'
    if (!window.confirm(question)) return
    setBusy(true)
    setError(null)
    try {
      onChange(await voidInvoice(invoice.id))
      setMessage(`Voided invoice ${invoice.invoiceNumber}.`)
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="max-w-4xl">
      <div className="print:hidden">
        <Link to="/invoices" className="text-sm text-brand-600 hover:underline">
          ← Invoices
        </Link>
        <div className="mt-2 flex items-center gap-3">
          <h1 className="text-2xl font-semibold">{invoice.invoiceNumber}</h1>
          <InvoiceStatusBadge invoice={invoice} />
          <div className="ml-auto flex gap-2">
            {canEdit && canReceivePayment && (
              <Link
                to={`/payments/new?invoiceId=${invoice.id}`}
                className="rounded-md bg-emerald-600 px-3 py-2 text-sm font-medium text-white hover:bg-emerald-700"
              >
                Record payment
              </Link>
            )}
            <button
              type="button"
              onClick={handleDownload}
              disabled={busy}
              className="rounded-md bg-brand-600 px-3 py-2 text-sm font-medium text-white hover:bg-brand-700 disabled:opacity-50"
            >
              Download PDF
            </button>
            <button
              type="button"
              onClick={() => window.print()}
              className="rounded-md border border-slate-300 bg-white px-3 py-2 text-sm hover:bg-slate-50"
            >
              Print
            </button>
            {canEdit && invoice.status === 'ISSUED' && (
              <button
                type="button"
                onClick={handleVoid}
                disabled={busy}
                className="rounded-md border border-red-200 bg-white px-3 py-2 text-sm text-red-700 hover:bg-red-50 disabled:opacity-50"
              >
                Void invoice
              </button>
            )}
          </div>
        </div>
        <Alert kind="success">{message}</Alert>
        <Alert>{error}</Alert>
      </div>

      <article className="mt-5 rounded-lg border border-slate-200 bg-white p-8 print:mt-0 print:border-0 print:p-0">
        {invoice.status === 'VOID' && (
          <p className="mb-6 rounded-md border border-red-200 bg-red-50 px-4 py-2 text-center text-sm font-semibold uppercase tracking-wide text-red-700">
            Void · cancelled on {formatDate(new Date(invoice.voidedAt).toLocaleDateString('en-CA'))}
          </p>
        )}

        <header className="flex flex-wrap justify-between gap-6">
          <div>
            <p className="text-lg font-semibold">{invoice.organizationName}</p>
            <p className="text-sm text-slate-600">
              {invoice.organizationGstin ? `GSTIN ${invoice.organizationGstin}` : 'Not registered for GST'}
            </p>
            <p className="text-sm text-slate-600">State: {stateName(invoice.organizationStateCode)}</p>
          </div>
          <div className="text-right">
            <p className="text-xl font-semibold uppercase tracking-wide text-slate-700">
              {invoice.organizationGstin ? 'Tax invoice' : 'Invoice'}
            </p>
            <dl className="mt-2 grid grid-cols-[auto_auto] gap-x-4 text-sm">
              <dt className="text-slate-500">Invoice no.</dt>
              <dd className="font-medium">{invoice.invoiceNumber}</dd>
              <dt className="text-slate-500">Invoice date</dt>
              <dd>{formatDate(invoice.invoiceDate)}</dd>
              <dt className="text-slate-500">Due date</dt>
              <dd>{formatDate(invoice.dueDate)}</dd>
            </dl>
          </div>
        </header>

        <section className="mt-8 flex flex-wrap justify-between gap-6 text-sm">
          <div>
            <h2 className="text-xs font-medium uppercase tracking-wide text-slate-500">Bill to</h2>
            <p className="mt-1 font-medium">{invoice.customerName}</p>
            {invoice.billingAddressLine1 && <p>{invoice.billingAddressLine1}</p>}
            {invoice.billingAddressLine2 && <p>{invoice.billingAddressLine2}</p>}
            {(invoice.billingCity || invoice.billingPostalCode) && (
              <p>{[invoice.billingCity, invoice.billingPostalCode].filter(Boolean).join(' ')}</p>
            )}
            {invoice.customerGstin && <p className="text-slate-600">GSTIN {invoice.customerGstin}</p>}
          </div>
          <div className="text-right">
            <h2 className="text-xs font-medium uppercase tracking-wide text-slate-500">Place of supply</h2>
            <p className="mt-1">{stateName(invoice.placeOfSupply)}</p>
          </div>
        </section>

        <table className="mt-8 w-full text-sm">
          <thead className="border-y border-slate-200 text-left text-xs uppercase tracking-wide text-slate-500">
            <tr>
              <th className="py-2 pr-2 font-medium">#</th>
              <th className="py-2 pr-2 font-medium">Item</th>
              <th className="py-2 pr-2 font-medium">HSN/SAC</th>
              <th className="py-2 pr-2 text-right font-medium">Qty</th>
              <th className="py-2 pr-2 text-right font-medium">Rate</th>
              <th className="py-2 pr-2 text-right font-medium">GST</th>
              {intraState && <th className="py-2 pr-2 text-right font-medium">CGST</th>}
              {intraState && <th className="py-2 pr-2 text-right font-medium">SGST</th>}
              {interState && <th className="py-2 pr-2 text-right font-medium">IGST</th>}
              <th className="py-2 text-right font-medium">Amount</th>
            </tr>
          </thead>
          <tbody>
            {invoice.lines.map((line) => (
              <tr key={line.id} className="border-b border-slate-100 align-top">
                <td className="py-2 pr-2 text-slate-500">{line.lineNumber}</td>
                <td className="py-2 pr-2">
                  {line.name}
                  {line.description && <div className="text-xs text-slate-500">{line.description}</div>}
                </td>
                <td className="py-2 pr-2 font-mono">{line.hsnSacCode ?? '—'}</td>
                <td className="py-2 pr-2 text-right tabular-nums">
                  {line.quantity} {line.unit}
                </td>
                <td className="py-2 pr-2 text-right tabular-nums">{formatRupees(line.unitPrice)}</td>
                <td className="py-2 pr-2 text-right">{line.gstRate}%</td>
                {intraState && <td className="py-2 pr-2 text-right tabular-nums">{formatRupees(line.cgstAmount)}</td>}
                {intraState && <td className="py-2 pr-2 text-right tabular-nums">{formatRupees(line.sgstAmount)}</td>}
                {interState && <td className="py-2 pr-2 text-right tabular-nums">{formatRupees(line.igstAmount)}</td>}
                <td className="py-2 text-right tabular-nums">{formatRupees(line.amount)}</td>
              </tr>
            ))}
          </tbody>
        </table>

        <div className="mt-6 flex flex-wrap justify-between gap-6">
          <div className="max-w-sm text-sm text-slate-600">
            {invoice.notes && (
              <>
                <h2 className="text-xs font-medium uppercase tracking-wide text-slate-500">Notes</h2>
                <p className="mt-1 whitespace-pre-line">{invoice.notes}</p>
              </>
            )}
          </div>
          <InvoiceTotals invoice={invoice} />
        </div>
      </article>

      {payments.length > 0 && (
        <section className="mt-5 rounded-lg border border-slate-200 bg-white p-5 print:hidden">
          <h2 className="mb-3 font-medium">Payments received</h2>
          <table className="min-w-full text-left text-sm">
            <thead className="border-b border-slate-200 text-xs uppercase tracking-wide text-slate-500">
              <tr>
                <th className="py-2 pr-3 font-medium">Payment</th>
                <th className="py-2 pr-3 font-medium">Date</th>
                <th className="py-2 pr-3 font-medium">Mode</th>
                <th className="py-2 pr-3 font-medium">Reference</th>
                <th className="py-2 text-right font-medium">Applied here</th>
              </tr>
            </thead>
            <tbody>
              {payments.map((payment) => (
                <tr key={payment.paymentId} className="border-b border-slate-100 last:border-0">
                  <td className="py-2 pr-3">
                    <Link to={`/payments/${payment.paymentId}`} className="font-medium text-brand-700 hover:underline">
                      Payment #{payment.paymentId}
                    </Link>
                  </td>
                  <td className="py-2 pr-3">{formatDate(payment.paymentDate)}</td>
                  <td className="py-2 pr-3">{PAYMENT_MODE_LABELS[payment.mode]}</td>
                  <td className="py-2 pr-3 font-mono text-xs">{payment.reference ?? '—'}</td>
                  <td className="py-2 text-right tabular-nums">{formatRupees(payment.amountApplied)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </section>
      )}
    </div>
  )
}
