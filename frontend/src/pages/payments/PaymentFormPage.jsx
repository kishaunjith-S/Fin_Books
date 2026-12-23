import { useEffect, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { listCustomers } from '../../api/customers'
import { errorMessage } from '../../api/errors'
import { getInvoice, listInvoices } from '../../api/invoices'
import { recordPayment } from '../../api/payments'
import Alert from '../../components/Alert'
import FormField, { inputClass } from '../../components/form/FormField'
import { FormSection } from '../../components/form/RecordFormLayout'
import { PAYMENT_MODES } from '../../constants/paymentModes'
import { formatDate } from '../../utils/dates'
import { formatRupees } from '../../utils/money'
import {
  allocatedPaise,
  applyOldestFirst,
  fromPaise,
  newPayment,
  toPaise,
  toPaymentRequest,
  validatePayment,
} from './paymentForm'

const MONEY = /^[0-9]{1,13}(\.[0-9]{1,2})?$/

/**
 * /payments/new: record a payment and split it across the customer's unpaid invoices.
 * /payments/new?invoiceId=12 (the invoice page's "Record payment"): starts with that
 * invoice's customer, and its balance as the amount, applied to it.
 */
export default function PaymentFormPage() {
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const fromInvoiceId = searchParams.get('invoiceId')

  const [values, setValues] = useState(newPayment)
  const [errors, setErrors] = useState({})
  const [formError, setFormError] = useState(null)
  const [saving, setSaving] = useState(false)
  const [customers, setCustomers] = useState([])
  // The last unpaid-invoice list loaded, tagged with the customer it belongs to.
  const [loaded, setLoaded] = useState({ customerId: null, invoices: [] })
  // The chosen customer's unpaid invoices, oldest first: null while they load, [] with no customer.
  // Worked out here rather than stored, so it can never belong to the wrong customer.
  const invoices = !values.customerId ? [] : loaded.customerId === values.customerId ? loaded.invoices : null

  // Customers for the picker; and, when coming from an invoice, start from it.
  useEffect(() => {
    let ignore = false
    listCustomers({ page: 0, size: 100 })
      .then((page) => {
        if (!ignore) setCustomers(page.content)
      })
      .catch((err) => {
        if (!ignore) setFormError(errorMessage(err))
      })
    if (fromInvoiceId) {
      getInvoice(fromInvoiceId)
        .then((invoice) => {
          if (ignore) return
          const balance = String(invoice.balanceDue)
          const amount = MONEY.test(balance) ? fromPaise(toPaise(balance)) : balance
          setValues((previous) => ({
            ...previous,
            customerId: String(invoice.customerId),
            amount,
            shares: { [invoice.id]: amount },
          }))
        })
        .catch((err) => {
          if (!ignore) setFormError(errorMessage(err))
        })
    }
    return () => {
      ignore = true
    }
  }, [fromInvoiceId])

  // The customer's unpaid invoices, oldest first (the order "Apply oldest first" fills).
  useEffect(() => {
    if (!values.customerId) return
    let ignore = false
    const customerId = values.customerId
    listInvoices({
      customerId: values.customerId,
      unpaid: true,
      sort: ['invoiceDate,asc', 'id,asc'],
      page: 0,
      size: 100,
    })
      .then((page) => {
        if (!ignore) setLoaded({ customerId, invoices: page.content })
      })
      .catch((err) => {
        if (!ignore) setFormError(errorMessage(err))
      })
    return () => {
      ignore = true
    }
  }, [values.customerId])

  function setField(name, value) {
    setValues((previous) => ({
      ...previous,
      [name]: value,
      // Another customer has other invoices: the old shares no longer apply.
      ...(name === 'customerId' ? { shares: {} } : {}),
    }))
    setErrors((previous) => ({ ...previous, [name]: undefined, shares: undefined }))
  }

  function setShare(invoiceId, text) {
    setValues((previous) => ({ ...previous, shares: { ...previous.shares, [invoiceId]: text } }))
    setErrors((previous) => ({ ...previous, [`shares.${invoiceId}`]: undefined, shares: undefined }))
  }

  function fillOldestFirst() {
    setValues((previous) => ({ ...previous, shares: applyOldestFirst(previous.amount, invoices ?? []) }))
    setErrors((previous) => Object.fromEntries(Object.entries(previous).filter(([key]) => !key.startsWith('shares'))))
  }

  async function handleSubmit(event) {
    event.preventDefault()
    setFormError(null)
    const found = validatePayment(values, invoices ?? [])
    setErrors(found)
    if (Object.keys(found).length > 0) {
      setFormError('Please fix the highlighted fields.')
      return
    }
    setSaving(true)
    try {
      const saved = await recordPayment(toPaymentRequest(values))
      navigate(`/payments/${saved.id}`, {
        state: { message: `Recorded ${formatRupees(saved.amount)} from ${saved.customerName}.` },
      })
    } catch (err) {
      const serverFieldErrors = err?.response?.data?.fieldErrors
      if (serverFieldErrors) setErrors(serverFieldErrors)
      setFormError(errorMessage(err))
      setSaving(false)
    }
  }

  function bind(name) {
    return {
      id: name,
      value: values[name],
      'aria-invalid': errors[name] ? true : undefined,
      'aria-describedby': errors[name] ? `${name}-error` : undefined,
      onChange: (event) => setField(name, event.target.value),
    }
  }

  const amountValid = MONEY.test(values.amount.trim())
  const unapplied = amountValid ? toPaise(values.amount) - allocatedPaise(values.shares) : null

  return (
    <div className="max-w-4xl">
      <Link to="/payments" className="text-sm text-brand-600 hover:underline">
        ← Payments received
      </Link>
      <h1 className="mt-2 text-2xl font-semibold">Record payment</h1>

      <Alert>{formError}</Alert>

      <form onSubmit={handleSubmit} noValidate className="mt-5 space-y-6">
        <FormSection title="Payment">
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            <FormField label="Customer" htmlFor="customerId" required error={errors.customerId} className="lg:col-span-2">
              <select {...bind('customerId')} className={inputClass}>
                <option value="">Select a customer</option>
                {customers.map((customer) => (
                  <option key={customer.id} value={customer.id}>
                    {customer.displayName}
                  </option>
                ))}
              </select>
            </FormField>
            <FormField label="Payment date" htmlFor="paymentDate" required error={errors.paymentDate}>
              <input type="date" {...bind('paymentDate')} className={inputClass} />
            </FormField>
            <FormField label="Amount received (₹)" htmlFor="amount" required error={errors.amount}>
              <input {...bind('amount')} inputMode="decimal" placeholder="0.00" className={inputClass} />
            </FormField>
            <FormField label="Mode" htmlFor="mode" required error={errors.mode}>
              <select {...bind('mode')} className={inputClass}>
                {PAYMENT_MODES.map(([value, label]) => (
                  <option key={value} value={value}>
                    {label}
                  </option>
                ))}
              </select>
            </FormField>
            <FormField label="Reference" htmlFor="reference" error={errors.reference} hint="UTR or cheque number">
              <input {...bind('reference')} maxLength={50} className={inputClass} />
            </FormField>
            <FormField label="Notes" htmlFor="notes" error={errors.notes} className="lg:col-span-3">
              <textarea {...bind('notes')} rows={2} maxLength={500} className={inputClass} />
            </FormField>
          </div>
        </FormSection>

        <FormSection title="Apply to invoices">
          {!values.customerId && <p className="text-sm text-slate-500">Choose a customer to see their unpaid invoices.</p>}
          {values.customerId && invoices === null && <p className="text-sm text-slate-500">Loading invoices…</p>}
          {values.customerId && invoices?.length === 0 && (
            <p className="text-sm text-slate-500">This customer has no unpaid invoices.</p>
          )}

          {invoices?.length > 0 && (
            <>
              <div className="mb-3 flex items-center justify-between">
                <button
                  type="button"
                  onClick={fillOldestFirst}
                  disabled={!amountValid}
                  className="rounded-md border border-slate-300 bg-white px-3 py-1.5 text-sm hover:bg-slate-50 disabled:opacity-40"
                >
                  Apply oldest first
                </button>
                {unapplied !== null && (
                  <p data-testid="unapplied" className={`text-sm ${unapplied === 0 ? 'text-emerald-700' : 'text-amber-700'}`}>
                    {unapplied === 0
                      ? 'Fully applied'
                      : unapplied > 0
                        ? `Not yet applied: ${formatRupees(fromPaise(unapplied))}`
                        : `Applied ${formatRupees(fromPaise(-unapplied))} more than received`}
                  </p>
                )}
              </div>
              <table className="min-w-full text-left text-sm">
                <thead className="border-b border-slate-200 text-xs uppercase tracking-wide text-slate-500">
                  <tr>
                    <th className="py-2 pr-3 font-medium">Invoice</th>
                    <th className="py-2 pr-3 font-medium">Date</th>
                    <th className="py-2 pr-3 font-medium">Due</th>
                    <th className="py-2 pr-3 text-right font-medium">Total</th>
                    <th className="py-2 pr-3 text-right font-medium">Balance due</th>
                    <th className="w-40 py-2 text-right font-medium">Payment (₹)</th>
                  </tr>
                </thead>
                <tbody>
                  {invoices.map((invoice) => {
                    const key = `shares.${invoice.id}`
                    return (
                      <tr key={invoice.id} className="border-b border-slate-100 align-top last:border-0">
                        <td className="py-2 pr-3 font-medium">{invoice.invoiceNumber}</td>
                        <td className="py-2 pr-3 whitespace-nowrap">{formatDate(invoice.invoiceDate)}</td>
                        <td className="py-2 pr-3 whitespace-nowrap">{formatDate(invoice.dueDate)}</td>
                        <td className="py-2 pr-3 text-right tabular-nums">{formatRupees(invoice.total)}</td>
                        <td className="py-2 pr-3 text-right tabular-nums">{formatRupees(invoice.balanceDue)}</td>
                        <td className="py-2 text-right">
                          <input
                            id={key}
                            aria-label={`Payment for ${invoice.invoiceNumber}`}
                            aria-invalid={errors[key] ? true : undefined}
                            aria-describedby={errors[key] ? `${key}-error` : undefined}
                            value={values.shares[invoice.id] ?? ''}
                            onChange={(event) => setShare(invoice.id, event.target.value)}
                            inputMode="decimal"
                            placeholder="0.00"
                            className={`${inputClass} text-right`}
                          />
                          {errors[key] && (
                            <p id={`${key}-error`} className="mt-1 text-xs text-red-600">
                              {errors[key]}
                            </p>
                          )}
                        </td>
                      </tr>
                    )
                  })}
                </tbody>
              </table>
            </>
          )}
          {errors.shares && <p className="mt-2 text-xs text-red-600">{errors.shares}</p>}
        </FormSection>

        <div className="flex items-center gap-3">
          <button
            type="submit"
            disabled={saving}
            className="rounded-md bg-brand-600 px-4 py-2 text-sm font-medium text-white hover:bg-brand-700 disabled:opacity-50"
          >
            {saving ? 'Saving…' : 'Record payment'}
          </button>
          <Link to="/payments" className="rounded-md px-4 py-2 text-sm text-slate-600 hover:bg-slate-100">
            Cancel
          </Link>
        </div>
      </form>
    </div>
  )
}
