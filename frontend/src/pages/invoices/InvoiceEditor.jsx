import { Link } from 'react-router'
import { usePermissions } from '../../auth/authContext'
import Alert from '../../components/Alert'
import FormField, { inputClass } from '../../components/form/FormField'
import { FormSection } from '../../components/form/RecordFormLayout'
import { GST_RATES } from '../../constants/gstRates'
import { GST_STATES } from '../../constants/gstStates'
import useInvoiceForm from '../../hooks/useInvoiceForm'
import { formatRupees } from '../../utils/money'
import InvoiceTotals from './InvoiceTotals'

const cellInputClass =
  'input px-2 py-1.5'

/** The draft invoice editor: header fields, the lines table and live totals from the backend. */
export default function InvoiceEditor({ draft, initialValues }) {
  const form = useInvoiceForm({ draft, initialValues })
  const { values, errors, preview } = form
  const { canEdit } = usePermissions()

  // Props for a header field: value, onChange and the error wiring.
  function bind(name) {
    return {
      id: name,
      value: values[name],
      'aria-invalid': errors[name] ? true : undefined,
      'aria-describedby': errors[name] ? `${name}-error` : undefined,
      onChange: (event) => form.setField(name, event.target.value),
    }
  }

  return (
    <div className="max-w-6xl">
      <Link to="/invoices" className="link text-sm">
        ← Invoices
      </Link>
      <div className="mt-2 flex items-center gap-3">
        <h1 className="text-2xl font-semibold tracking-tight text-slate-900">{form.isEdit ? `Draft #${draft.id}` : 'New invoice'}</h1>
        <span className="rounded-full bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-600">Draft</span>
      </div>
      <p className="mt-1 text-sm text-slate-500">
        A draft has no number yet. Issuing gives it the next number and locks it.
      </p>

      <Alert>{form.formError}</Alert>
      {!canEdit && <p className="mt-2 text-sm text-slate-500">You have view-only access.</p>}

      <form onSubmit={form.handleSave} noValidate className="mt-5">
        {/* Disabled for viewers: every input and button inside stops working (Cancel is a link). */}
        <fieldset disabled={!canEdit} className="space-y-6">
        <FormSection title="Customer and dates">
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <FormField label="Customer" htmlFor="customerId" required error={errors.customerId} className="lg:col-span-2">
              <select {...bind('customerId')} className={inputClass}>
                <option value="">Select a customer</option>
                {form.customerOptions.map((customer) => (
                  <option key={customer.id} value={customer.id}>
                    {customer.displayName}
                  </option>
                ))}
              </select>
            </FormField>
            <FormField label="Invoice date" htmlFor="invoiceDate" required error={errors.invoiceDate}>
              <input type="date" {...bind('invoiceDate')} className={inputClass} />
            </FormField>
            <FormField label="Due date" htmlFor="dueDate" error={errors.dueDate} hint="From the customer's payment terms">
              <input type="date" {...bind('dueDate')} className={inputClass} />
            </FormField>
            <FormField label="Place of supply" htmlFor="placeOfSupply" error={errors.placeOfSupply}
              hint="Same state as yours: CGST + SGST. Another state: IGST." className="lg:col-span-2">
              <select {...bind('placeOfSupply')} className={inputClass}>
                <option value="">The customer's state</option>
                {GST_STATES.map((state) => (
                  <option key={state.code} value={state.code}>
                    {state.code} – {state.name}
                  </option>
                ))}
              </select>
            </FormField>
          </div>
        </FormSection>

        <FormSection title="Lines">
          <LinesTable form={form} />
          {errors.lines && <p className="mt-2 text-xs text-red-600">{errors.lines}</p>}
          <button
            type="button"
            onClick={form.addLine}
            className="btn btn-secondary btn-sm mt-3"
          >
            + Add line
          </button>
        </FormSection>

        <div className="flex flex-wrap items-start justify-between gap-6 max-sm:flex-col max-sm:items-stretch">
          <FormField label="Notes" htmlFor="notes" error={errors.notes} hint="Printed on the invoice"
            className="min-w-0 flex-1 sm:min-w-72">
            <textarea {...bind('notes')} rows={3} maxLength={1000} className={inputClass} />
          </FormField>

          <div>
            {preview && <InvoiceTotals invoice={preview} stale={form.previewStale} />}
            {!preview && <p className="text-sm text-slate-500 sm:w-72">Totals appear once a customer and a complete line are entered.</p>}
            {form.previewError && <p className="mt-2 text-xs text-red-600 sm:w-72">{form.previewError}</p>}
            {preview && !preview.organizationGstin && (
              <p className="mt-2 text-xs text-slate-500 sm:w-72">
                Your organization has no GSTIN, so no GST is charged.
              </p>
            )}
          </div>
        </div>

        <div className="flex items-center gap-3">
          <button
            type="submit"
            disabled={form.busy}
            className="btn btn-secondary"
          >
            Save draft
          </button>
          <button
            type="button"
            onClick={form.handleIssue}
            disabled={form.busy}
            className="btn btn-primary"
          >
            Issue invoice
          </button>
          <Link to="/invoices" className="rounded-md px-4 py-2 text-sm text-slate-600 hover:bg-slate-100">
            Cancel
          </Link>
          {form.isEdit && (
            <button
              type="button"
              onClick={form.handleDelete}
              disabled={form.busy}
              className="btn btn-danger btn-sm ml-auto"
            >
              Delete draft
            </button>
          )}
        </div>
        </fieldset>
      </form>
    </div>
  )
}

// On a phone each line is a card: the table's header row is hidden, so each field shows its own
// small label (aria-hidden: the inputs already have full labels like "Line 2 quantity").
const phoneLabel = 'mb-1 block text-xs font-medium text-slate-500 md:hidden'

function LinesTable({ form }) {
  const { values, errors, items, preview } = form

  return (
    <div className="md:overflow-x-auto">
      <table className="min-w-full text-left text-sm max-md:block">
        <thead className="text-xs uppercase tracking-wide text-slate-500 max-md:hidden">
          <tr>
            <th className="w-8 pb-2 font-medium">#</th>
            <th className="min-w-56 pb-2 pr-2 font-medium">Item and description</th>
            <th className="w-28 pb-2 pr-2 font-medium">HSN/SAC</th>
            <th className="min-w-20 pb-2 pr-2 font-medium">Qty</th>
            <th className="w-32 pb-2 pr-2 font-medium">Price (₹)</th>
            <th className="min-w-24 pb-2 pr-2 font-medium">GST</th>
            <th className="w-32 pb-2 text-right font-medium">Amount</th>
            <th className="w-8 pb-2" />
          </tr>
        </thead>
        <tbody className="max-md:block max-md:space-y-3">
          {values.lines.map((line, index) => {
            const number = index + 1
            // Props for one cell input. Labels are for screen readers: "Line 2 quantity".
            const cell = (field, label) => {
              const key = `lines[${index}].${field}`
              return {
                id: key,
                'aria-label': `Line ${number} ${label}`,
                value: line[field],
                'aria-invalid': errors[key] ? true : undefined,
                'aria-describedby': errors[key] ? `${key}-error` : undefined,
                onChange: (event) => form.setLineField(index, field, event.target.value),
                className: cellInputClass,
              }
            }
            const error = (field) => {
              const key = `lines[${index}].${field}`
              return errors[key] && <p id={`${key}-error`} className="mt-1 text-xs text-red-600">{errors[key]}</p>
            }
            // A saved line may point at an item that is now inactive (not in the picker): keep it visible.
            const itemMissing = line.itemId && !items.some((item) => String(item.id) === line.itemId)
            const rates = GST_RATES.includes(line.gstRate) ? GST_RATES : [...GST_RATES, line.gstRate]
            const amount = preview?.lines?.[index]?.amount

            return (
              <tr key={line.key} className="align-top max-md:relative max-md:grid max-md:grid-cols-2 max-md:gap-x-3
                max-md:gap-y-2 max-md:rounded-lg max-md:border max-md:border-slate-200 max-md:p-3">
                <td className="py-1.5 pr-2 pt-3 text-slate-500 max-md:col-span-2 max-md:p-0 max-md:text-xs max-md:font-semibold">
                  <span className="md:hidden">Line </span>{number}
                </td>
                <td className="py-1.5 pr-2 max-md:col-span-2 max-md:p-0">
                  <span aria-hidden="true" className={phoneLabel}>Item</span>
                  <select {...cell('itemId', 'item')}>
                    <option value="">— One-off line —</option>
                    {items.map((item) => (
                      <option key={item.id} value={item.id}>
                        {item.name}
                      </option>
                    ))}
                    {itemMissing && <option value={line.itemId}>{line.name} (inactive)</option>}
                  </select>
                  {/* Picker, name and description stacked in one column, so none gets squeezed. */}
                  <input {...cell('name', 'name')} maxLength={150} placeholder="Name on the invoice"
                    className={`${cellInputClass} mt-1`} />
                  {error('name')}
                  <input {...cell('description', 'description')} maxLength={500} placeholder="Description (optional)"
                    className={`${cellInputClass} mt-1 text-xs`} />
                </td>
                <td className="py-1.5 pr-2 max-md:p-0">
                  <span aria-hidden="true" className={phoneLabel}>HSN/SAC</span>
                  <input {...cell('hsnSacCode', 'HSN/SAC code')} inputMode="numeric" maxLength={8}
                    className={`${cellInputClass} font-mono`} />
                  {error('hsnSacCode')}
                </td>
                <td className="py-1.5 pr-2 max-md:p-0">
                  <span aria-hidden="true" className={phoneLabel}>Quantity</span>
                  <input {...cell('quantity', 'quantity')} inputMode="decimal" />
                  {line.unit && <p className="mt-1 text-xs text-slate-500">{line.unit}</p>}
                  {error('quantity')}
                </td>
                <td className="py-1.5 pr-2 max-md:p-0">
                  <span aria-hidden="true" className={phoneLabel}>Price (₹)</span>
                  <input {...cell('unitPrice', 'unit price')} inputMode="decimal" placeholder="0.00" />
                  {error('unitPrice')}
                </td>
                <td className="py-1.5 pr-2 max-md:p-0">
                  <span aria-hidden="true" className={phoneLabel}>GST</span>
                  <select {...cell('gstRate', 'GST rate')}>
                    {rates.map((rate) => (
                      <option key={rate} value={rate}>
                        {rate}%
                      </option>
                    ))}
                  </select>
                </td>
                <td
                  data-testid={`line-${number}-amount`}
                  className={`py-1.5 pt-3 text-right tabular-nums max-md:col-span-2 max-md:flex max-md:items-center
                    max-md:justify-between max-md:border-t max-md:border-slate-100 max-md:p-0 max-md:pt-2 max-md:font-semibold
                    ${form.previewStale ? 'opacity-50' : ''}`}
                >
                  <span aria-hidden="true" className={phoneLabel}>Amount</span>
                  {amount === undefined ? '—' : formatRupees(amount)}
                </td>
                <td className="py-1.5 pl-2 pt-2 max-md:absolute max-md:right-2 max-md:top-2 max-md:p-0">
                  {values.lines.length > 1 && (
                    <button
                      type="button"
                      onClick={() => form.removeLine(index)}
                      aria-label={`Remove line ${number}`}
                      className="rounded px-1.5 text-slate-400 hover:bg-red-50 hover:text-red-600"
                    >
                      ✕
                    </button>
                  )}
                </td>
              </tr>
            )
          })}
        </tbody>
      </table>
    </div>
  )
}
