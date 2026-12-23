import { useEffect, useState } from 'react'
import { usePermissions } from '../../auth/authContext'
import { Link, useLocation, useNavigate, useParams } from 'react-router'
import { errorMessage } from '../../api/errors'
import { deletePayment, getPayment } from '../../api/payments'
import Alert from '../../components/Alert'
import { PAYMENT_MODE_LABELS } from '../../constants/paymentModes'
import { formatDate } from '../../utils/dates'
import { formatRupees } from '../../utils/money'

/** /payments/:id: one payment and how it was split. Payments are not edited: delete and record again. */
export default function PaymentPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const { canEdit } = usePermissions()
  const flashMessage = useLocation().state?.message
  const [payment, setPayment] = useState(null)
  const [error, setError] = useState(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    let ignore = false
    getPayment(id)
      .then((loaded) => {
        if (!ignore) setPayment(loaded)
      })
      .catch((err) => {
        if (!ignore) setError(errorMessage(err))
      })
    return () => {
      ignore = true
    }
  }, [id])

  async function handleDelete() {
    const question = `Delete this payment of ${formatRupees(payment.amount)}? `
      + 'The invoices it paid will owe that money again. This cannot be undone.'
    if (!window.confirm(question)) return
    setBusy(true)
    setError(null)
    try {
      await deletePayment(payment.id)
      navigate('/payments', { state: { message: `Deleted payment #${payment.id}.` } })
    } catch (err) {
      setError(errorMessage(err))
      setBusy(false)
    }
  }

  if (!payment) {
    return error ? (
      <div>
        <Alert>{error}</Alert>
        <Link to="/payments" className="mt-4 inline-block text-sm text-brand-600 hover:underline">
          Back to payments
        </Link>
      </div>
    ) : (
      <p className="text-sm text-slate-500">Loading…</p>
    )
  }

  return (
    <div className="max-w-3xl">
      <Link to="/payments" className="text-sm text-brand-600 hover:underline">
        ← Payments received
      </Link>
      <div className="mt-2 flex items-center gap-3">
        <h1 className="text-2xl font-semibold">Payment #{payment.id}</h1>
        {canEdit && (
          <button
            type="button"
            onClick={handleDelete}
            disabled={busy}
            className="ml-auto rounded-md border border-red-200 bg-white px-3 py-2 text-sm text-red-700 hover:bg-red-50 disabled:opacity-50"
          >
            Delete payment
          </button>
        )}
      </div>
      <Alert kind="success">{flashMessage}</Alert>
      <Alert>{error}</Alert>

      <section className="mt-5 rounded-lg border border-slate-200 bg-white p-5">
        <dl className="grid gap-4 text-sm sm:grid-cols-3">
          <Fact label="Customer">{payment.customerName}</Fact>
          <Fact label="Amount received">
            <span className="text-lg font-semibold">{formatRupees(payment.amount)}</span>
          </Fact>
          <Fact label="Payment date">{formatDate(payment.paymentDate)}</Fact>
          <Fact label="Mode">{PAYMENT_MODE_LABELS[payment.mode]}</Fact>
          <Fact label="Reference">{payment.reference ?? '—'}</Fact>
          {payment.notes && <Fact label="Notes">{payment.notes}</Fact>}
        </dl>
      </section>

      <section className="mt-5 rounded-lg border border-slate-200 bg-white p-5">
        <h2 className="mb-3 font-medium">Applied to</h2>
        <table className="min-w-full text-left text-sm">
          <thead className="border-b border-slate-200 text-xs uppercase tracking-wide text-slate-500">
            <tr>
              <th className="py-2 pr-3 font-medium">Invoice</th>
              <th className="py-2 pr-3 font-medium">Date</th>
              <th className="py-2 pr-3 text-right font-medium">Invoice total</th>
              <th className="py-2 text-right font-medium">Amount applied</th>
            </tr>
          </thead>
          <tbody>
            {payment.allocations.map((allocation) => (
              <tr key={allocation.invoiceId} className="border-b border-slate-100 last:border-0">
                <td className="py-2 pr-3">
                  <Link to={`/invoices/${allocation.invoiceId}`} className="font-medium text-brand-700 hover:underline">
                    {allocation.invoiceNumber}
                  </Link>
                </td>
                <td className="py-2 pr-3">{formatDate(allocation.invoiceDate)}</td>
                <td className="py-2 pr-3 text-right tabular-nums">{formatRupees(allocation.invoiceTotal)}</td>
                <td className="py-2 text-right tabular-nums">{formatRupees(allocation.amount)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </section>
    </div>
  )
}

function Fact({ label, children }) {
  return (
    <div>
      <dt className="text-xs font-medium uppercase tracking-wide text-slate-500">{label}</dt>
      <dd className="mt-1">{children}</dd>
    </div>
  )
}
