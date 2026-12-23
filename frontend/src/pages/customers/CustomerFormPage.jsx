import { useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import {
  createCustomer,
  deleteCustomer,
  getCustomer,
  setCustomerActive,
  updateCustomer,
} from '../../api/customers'
import { errorMessage } from '../../api/errors'
import FormField, { inputClass } from '../../components/form/FormField'
import StatusBadge from '../../components/StatusBadge'
import { GST_STATES } from '../../constants/gstStates'
import { EMPTY_CUSTOMER, toFormValues, toRequestBody, validateCustomer } from './customerForm'

/**
 * /customers/new and /customers/:id share one form.
 * The key makes React build a fresh form when the id changes (e.g. edit -> new),
 * instead of reusing the old one with stale values.
 */
export default function CustomerFormPage() {
  const { id } = useParams()
  return <CustomerForm key={id ?? 'new'} id={id} />
}

function CustomerForm({ id }) {
  const isEdit = id !== undefined
  const navigate = useNavigate()

  const [values, setValues] = useState(EMPTY_CUSTOMER)
  const [fieldErrors, setFieldErrors] = useState({})
  const [formError, setFormError] = useState(null)
  const [saving, setSaving] = useState(false)
  // Edit mode only: the customer as last returned by the server (status, timestamps).
  const [customer, setCustomer] = useState(null)
  const [loadError, setLoadError] = useState(null)

  useEffect(() => {
    if (!isEdit) return
    let ignore = false
    getCustomer(id)
      .then((loaded) => {
        if (ignore) return
        setCustomer(loaded)
        setValues(toFormValues(loaded))
      })
      .catch((err) => {
        if (!ignore) setLoadError(errorMessage(err))
      })
    return () => {
      ignore = true
    }
  }, [id, isEdit])

  // Props for one input: its value, and an onChange that also clears its error.
  function bind(name) {
    return {
      id: name,
      name,
      value: values[name],
      'aria-invalid': fieldErrors[name] ? true : undefined,
      'aria-describedby': fieldErrors[name] ? `${name}-error` : undefined,
      onChange: (event) => handleChange(name, event.target.value),
    }
  }

  function handleChange(name, value) {
    const changes = { [name]: value }

    // Convenience: a GSTIN starts with the state code, so fill the state if it is still empty.
    if (name === 'gstin' && !values.stateCode) {
      const prefix = value.slice(0, 2)
      if (GST_STATES.some((state) => state.code === prefix)) changes.stateCode = prefix
    }

    setValues((previous) => ({ ...previous, ...changes }))
    // Clear the error of every field that just changed (including an auto-filled state).
    setFieldErrors((previous) => {
      const next = { ...previous }
      for (const key of Object.keys(changes)) delete next[key]
      return next
    })
  }

  async function handleSubmit(event) {
    event.preventDefault() // stop the browser's own full-page form submit
    setFormError(null)

    const errors = validateCustomer(values)
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors)
      return
    }

    setSaving(true)
    try {
      const body = toRequestBody(values)
      const saved = isEdit ? await updateCustomer(id, body) : await createCustomer(body)
      navigate('/customers', { state: { message: `Saved "${saved.displayName}".` } })
    } catch (err) {
      // 400: the backend's field errors go next to the matching inputs.
      // 409 and others: one message above the form.
      const serverFieldErrors = err?.response?.data?.fieldErrors
      if (serverFieldErrors) setFieldErrors(serverFieldErrors)
      setFormError(errorMessage(err))
      setSaving(false)
    }
  }

  async function handleToggleActive() {
    setFormError(null)
    try {
      setCustomer(await setCustomerActive(id, !customer.active))
    } catch (err) {
      setFormError(errorMessage(err))
    }
  }

  async function handleDelete() {
    if (!window.confirm(`Delete "${customer.displayName}" permanently? This cannot be undone.`)) return
    setFormError(null)
    try {
      await deleteCustomer(id)
      navigate('/customers', { state: { message: `Deleted "${customer.displayName}".` } })
    } catch (err) {
      setFormError(errorMessage(err))
    }
  }

  if (loadError) {
    return (
      <div>
        <p role="alert" className="rounded-md bg-red-50 px-4 py-3 text-sm text-red-700">
          {loadError}
        </p>
        <Link to="/customers" className="mt-4 inline-block text-sm text-brand-600 hover:underline">
          Back to customers
        </Link>
      </div>
    )
  }
  if (isEdit && !customer) return <p className="text-sm text-slate-500">Loading…</p>

  return (
    <div className="max-w-3xl">
      <Link to="/customers" className="text-sm text-brand-600 hover:underline">
        ← Customers
      </Link>
      <div className="mt-2 flex items-center gap-3">
        <h1 className="text-2xl font-semibold">{isEdit ? customer.displayName : 'New customer'}</h1>
        {isEdit && <StatusBadge active={customer.active} />}
      </div>

      {formError && (
        <p role="alert" className="mt-4 rounded-md bg-red-50 px-4 py-3 text-sm text-red-700">
          {formError}
        </p>
      )}

      {/* noValidate: we show our own messages instead of the browser's pop-ups. */}
      <form onSubmit={handleSubmit} noValidate className="mt-5 space-y-6">
        <section className="rounded-lg border border-slate-200 bg-white p-5">
          <h2 className="mb-4 font-medium">Basic details</h2>

          <fieldset className="mb-4">
            <legend className="mb-1 text-sm font-medium text-slate-700">Customer type</legend>
            <div className="flex gap-5 text-sm">
              {[
                ['BUSINESS', 'Business'],
                ['INDIVIDUAL', 'Individual'],
              ].map(([value, label]) => (
                <label key={value} className="flex items-center gap-2">
                  <input
                    type="radio"
                    name="customerType"
                    value={value}
                    checked={values.customerType === value}
                    onChange={() => handleChange('customerType', value)}
                  />
                  {label}
                </label>
              ))}
            </div>
          </fieldset>

          <div className="grid gap-4 sm:grid-cols-2">
            <FormField label="Display name" htmlFor="displayName" required error={fieldErrors.displayName}
              hint="The name shown on invoices and lists">
              <input {...bind('displayName')} maxLength={150} className={inputClass} />
            </FormField>
            <FormField label="Company name" htmlFor="companyName" error={fieldErrors.companyName}>
              <input {...bind('companyName')} maxLength={150} className={inputClass} />
            </FormField>
            <FormField label="Email" htmlFor="email" error={fieldErrors.email}>
              <input {...bind('email')} type="email" maxLength={254} className={inputClass} />
            </FormField>
            <FormField label="Phone" htmlFor="phone" error={fieldErrors.phone}>
              <input {...bind('phone')} type="tel" maxLength={20} className={inputClass} />
            </FormField>
          </div>
        </section>

        <section className="rounded-lg border border-slate-200 bg-white p-5">
          <h2 className="mb-4 font-medium">Tax and terms</h2>
          <div className="grid gap-4 sm:grid-cols-3">
            <FormField label="GSTIN" htmlFor="gstin" error={fieldErrors.gstin} hint="Leave empty if unregistered">
              <input {...bind('gstin')} maxLength={15} className={`${inputClass} font-mono uppercase`} />
            </FormField>
            <FormField label="Place of supply (state)" htmlFor="stateCode" required error={fieldErrors.stateCode}>
              <select {...bind('stateCode')} className={inputClass}>
                <option value="">Select a state</option>
                {GST_STATES.map((state) => (
                  <option key={state.code} value={state.code}>
                    {state.code} – {state.name}
                  </option>
                ))}
              </select>
            </FormField>
            <FormField label="Payment terms (days)" htmlFor="paymentTermsDays" required
              error={fieldErrors.paymentTermsDays}>
              <input {...bind('paymentTermsDays')} type="number" min={0} max={365} className={inputClass} />
            </FormField>
          </div>
        </section>

        <section className="rounded-lg border border-slate-200 bg-white p-5">
          <h2 className="mb-4 font-medium">Billing address</h2>
          <div className="grid gap-4 sm:grid-cols-2">
            <FormField label="Address line 1" htmlFor="billingAddressLine1" error={fieldErrors.billingAddressLine1}>
              <input {...bind('billingAddressLine1')} maxLength={200} className={inputClass} />
            </FormField>
            <FormField label="Address line 2" htmlFor="billingAddressLine2" error={fieldErrors.billingAddressLine2}>
              <input {...bind('billingAddressLine2')} maxLength={200} className={inputClass} />
            </FormField>
            <FormField label="City" htmlFor="billingCity" error={fieldErrors.billingCity}>
              <input {...bind('billingCity')} maxLength={100} className={inputClass} />
            </FormField>
            <FormField label="PIN code" htmlFor="billingPostalCode" error={fieldErrors.billingPostalCode}>
              <input {...bind('billingPostalCode')} inputMode="numeric" maxLength={6} className={inputClass} />
            </FormField>
          </div>
        </section>

        <div className="flex items-center gap-3">
          <button
            type="submit"
            disabled={saving}
            className="rounded-md bg-brand-600 px-4 py-2 text-sm font-medium text-white hover:bg-brand-700 disabled:opacity-50"
          >
            {saving ? 'Saving…' : isEdit ? 'Save changes' : 'Create customer'}
          </button>
          <Link to="/customers" className="rounded-md px-4 py-2 text-sm text-slate-600 hover:bg-slate-100">
            Cancel
          </Link>

          {isEdit && (
            <div className="ml-auto flex gap-2">
              <button
                type="button"
                onClick={handleToggleActive}
                className="rounded-md border border-slate-300 bg-white px-3 py-2 text-sm hover:bg-slate-50"
              >
                {customer.active ? 'Mark as inactive' : 'Mark as active'}
              </button>
              <button
                type="button"
                onClick={handleDelete}
                className="rounded-md border border-red-200 bg-white px-3 py-2 text-sm text-red-700 hover:bg-red-50"
              >
                Delete
              </button>
            </div>
          )}
        </div>
      </form>
    </div>
  )
}
