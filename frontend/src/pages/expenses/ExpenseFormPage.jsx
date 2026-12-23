import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router'
import { errorMessage } from '../../api/errors'
import { listExpenseCategories } from '../../api/expenseCategories'
import { previewExpenseTax } from '../../api/expenses'
import { listVendors } from '../../api/vendors'
import Alert from '../../components/Alert'
import FormField, { inputClass } from '../../components/form/FormField'
import RecordFormLayout, { FormSection } from '../../components/form/RecordFormLayout'
import { GST_RATES } from '../../constants/gstRates'
import { PAYMENT_MODES } from '../../constants/paymentModes'
import useDebouncedValue from '../../hooks/useDebouncedValue'
import useRecordForm from '../../hooks/useRecordForm'
import { formatRupees } from '../../utils/money'
import {
  chargesGst,
  expenseApi,
  expenseName,
  newExpense,
  toExpenseRequest,
  toTaxRequest,
  validateExpense,
} from './expenseForm'

const PREVIEW_DELAY_MS = 400

/** /expenses/new and /expenses/:id share one form; the key gives each its own state. */
export default function ExpenseFormPage() {
  const { id } = useParams()
  return <ExpenseForm key={id ?? 'new'} id={id} />
}

function ExpenseForm({ id }) {
  // Worked out once per form, so "today" is the day the form was opened.
  const [emptyValues] = useState(newExpense)
  const form = useRecordForm({
    id,
    emptyValues,
    validate: validateExpense,
    api: expenseApi,
    listPath: '/expenses',
    toRequest: toExpenseRequest,
    nameOf: expenseName,
  })
  const { values, fieldErrors: errors, bind } = form

  const [categories, setCategories] = useState([])
  const [vendors, setVendors] = useState([])
  const [pickerError, setPickerError] = useState(null)

  useEffect(() => {
    let ignore = false
    Promise.all([listExpenseCategories(), listVendors({ page: 0, size: 100 })])
      .then(([categoryList, vendorPage]) => {
        if (ignore) return
        setCategories(categoryList)
        setVendors(vendorPage.content)
      })
      .catch((err) => {
        if (!ignore) setPickerError(errorMessage(err))
      })
    return () => {
      ignore = true
    }
  }, [])

  // Offer the active ones, plus the one this expense already has (it may be inactive now).
  const categoryOptions = categories.filter((c) => c.active || String(c.id) === values.categoryId)
  const vendorOptions = vendors.filter((v) => v.active || String(v.id) === values.vendorId)
  const vendor = vendors.find((v) => String(v.id) === values.vendorId)
  const gstApplies = chargesGst(vendor)

  // --- live tax from the backend (the same rules as saving) ---
  const taxRequest = toTaxRequest(values)
  const taxJson = taxRequest ? JSON.stringify(taxRequest) : null
  const debouncedJson = useDebouncedValue(taxJson, PREVIEW_DELAY_MS)
  const [preview, setPreview] = useState({ key: null, data: null, error: null })

  useEffect(() => {
    if (debouncedJson === null) return
    const controller = new AbortController()
    previewExpenseTax(JSON.parse(debouncedJson), controller.signal)
      .then((data) => setPreview({ key: debouncedJson, data, error: null }))
      .catch((err) => {
        if (controller.signal.aborted) return
        setPreview((previous) => ({ ...previous, key: debouncedJson, error: errorMessage(err) }))
      })
    return () => controller.abort()
  }, [debouncedJson])

  const tax = taxJson ? preview.data : null
  const taxIsCurrent = preview.key === taxJson

  return (
    <RecordFormLayout
      form={form}
      listPath="/expenses"
      listLabel="Expenses"
      newTitle="New expense"
      createLabel="Save expense"
      hasStatus={false}
    >
      <Alert>{pickerError}</Alert>

      <FormSection title="Expense">
        <div className="grid gap-4 sm:grid-cols-2">
          <FormField label="Date" htmlFor="expenseDate" required error={errors.expenseDate}>
            <input type="date" {...bind('expenseDate')} className={inputClass} />
          </FormField>
          <FormField
            label="Category"
            htmlFor="categoryId"
            required
            error={errors.categoryId}
            hint={<Link to="/expenses/categories" className="text-brand-600 hover:underline">Manage categories</Link>}
          >
            <select {...bind('categoryId')} className={inputClass}>
              <option value="">Select a category</option>
              {categoryOptions.map((category) => (
                <option key={category.id} value={category.id}>
                  {category.name}
                  {category.active ? '' : ' (inactive)'}
                </option>
              ))}
            </select>
          </FormField>
          <FormField label="Vendor" htmlFor="vendorId" error={errors.vendorId} hint="Optional">
            <select {...bind('vendorId')} className={inputClass}>
              <option value="">No vendor</option>
              {vendorOptions.map((v) => (
                <option key={v.id} value={v.id}>
                  {v.displayName}
                  {v.active ? '' : ' (inactive)'}
                </option>
              ))}
            </select>
          </FormField>
          <FormField label="Description" htmlFor="description" error={errors.description}>
            <input {...bind('description')} maxLength={200} placeholder="e.g. Laptop for the new hire" className={inputClass} />
          </FormField>
        </div>
      </FormSection>

      <FormSection title="Amount and tax">
        <div className="grid gap-4 sm:grid-cols-3">
          <FormField label="Amount (₹)" htmlFor="amount" required error={errors.amount} hint="Before GST">
            <input {...bind('amount')} inputMode="decimal" placeholder="0.00" className={inputClass} />
          </FormField>
          <FormField
            label="GST rate"
            htmlFor="gstRate"
            error={errors.gstRate}
            hint={gstApplies ? null : vendor ? 'No GST: this vendor has no GSTIN' : 'No GST without a GST-registered vendor'}
          >
            {/* Only a vendor with a GSTIN can charge GST; the backend stores 0 otherwise. */}
            <select
              {...bind('gstRate')}
              value={gstApplies ? values.gstRate : ''}
              disabled={!gstApplies}
              className={`${inputClass} disabled:bg-slate-100 disabled:text-slate-500`}
            >
              {!gstApplies && <option value="">No GST</option>}
              {(GST_RATES.includes(values.gstRate) ? GST_RATES : [...GST_RATES, values.gstRate]).map((rate) => (
                <option key={rate} value={rate}>
                  {rate}%
                </option>
              ))}
            </select>
          </FormField>
          <FormField label="Paid by" htmlFor="mode" required error={errors.mode}>
            <select {...bind('mode')} className={inputClass}>
              {PAYMENT_MODES.map(([value, label]) => (
                <option key={value} value={value}>
                  {label}
                </option>
              ))}
            </select>
          </FormField>
        </div>

        <TaxSummary tax={tax} current={taxIsCurrent} error={taxJson ? preview.error : null} />

        <div className="mt-4 grid gap-4 sm:grid-cols-2">
          <FormField label="Reference" htmlFor="reference" error={errors.reference} hint="Bill or UTR number">
            <input {...bind('reference')} maxLength={50} className={inputClass} />
          </FormField>
          <FormField label="Notes" htmlFor="notes" error={errors.notes}>
            <textarea {...bind('notes')} rows={2} maxLength={500} className={inputClass} />
          </FormField>
        </div>
      </FormSection>
    </RecordFormLayout>
  )
}

/** The backend's figures for the amount typed; dimmed while a newer answer is on its way. */
function TaxSummary({ tax, current, error }) {
  if (error) return <p className="mt-4 text-sm text-red-600">{error}</p>
  if (!tax) return <p className="mt-4 text-sm text-slate-500">Type an amount to see the tax and total.</p>

  const rows = [['Amount', tax.amount]]
  if (Number(tax.cgstAmount) > 0) {
    rows.push([`CGST (${Number(tax.gstRate) / 2}%)`, tax.cgstAmount], [`SGST (${Number(tax.gstRate) / 2}%)`, tax.sgstAmount])
  }
  if (Number(tax.igstAmount) > 0) rows.push([`IGST (${Number(tax.gstRate)}%)`, tax.igstAmount])

  return (
    <dl data-testid="tax-summary" className={`mt-4 ml-auto max-w-xs space-y-1 text-sm ${current ? '' : 'opacity-50'}`}>
      {rows.map(([label, amount]) => (
        <div key={label} className="flex justify-between">
          <dt className="text-slate-600">{label}</dt>
          <dd className="tabular-nums">{formatRupees(amount)}</dd>
        </div>
      ))}
      <div className="flex justify-between border-t border-slate-200 pt-1 font-semibold">
        <dt>Total</dt>
        <dd className="tabular-nums">{formatRupees(tax.total)}</dd>
      </div>
    </dl>
  )
}
