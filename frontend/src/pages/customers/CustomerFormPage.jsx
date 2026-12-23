import { useParams } from 'react-router'
import FormField, { inputClass } from '../../components/form/FormField'
import RecordFormLayout, { FormSection } from '../../components/form/RecordFormLayout'
import StateSelect from '../../components/form/StateSelect'
import useRecordForm from '../../hooks/useRecordForm'
import { toContactRequest } from '../../utils/validation'
import { customerApi, EMPTY_CUSTOMER, validateCustomer } from './customerForm'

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
  const form = useRecordForm({
    id,
    emptyValues: EMPTY_CUSTOMER,
    validate: validateCustomer,
    api: customerApi,
    listPath: '/customers',
    toRequest: toContactRequest,
  })
  const { values, fieldErrors: errors, bind, handleChange } = form

  return (
    <RecordFormLayout
      form={form}
      listPath="/customers"
      listLabel="Customers"
      newTitle="New customer"
      createLabel="Create customer"
    >
      <FormSection title="Basic details">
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
          <FormField label="Display name" htmlFor="displayName" required error={errors.displayName}
            hint="The name shown on invoices and lists">
            <input {...bind('displayName')} maxLength={150} className={inputClass} />
          </FormField>
          <FormField label="Company name" htmlFor="companyName" error={errors.companyName}>
            <input {...bind('companyName')} maxLength={150} className={inputClass} />
          </FormField>
          <FormField label="Email" htmlFor="email" error={errors.email}>
            <input {...bind('email')} type="email" maxLength={254} className={inputClass} />
          </FormField>
          <FormField label="Phone" htmlFor="phone" error={errors.phone}>
            <input {...bind('phone')} type="tel" maxLength={20} className={inputClass} />
          </FormField>
        </div>
      </FormSection>

      <FormSection title="Tax and terms">
        <div className="grid gap-4 sm:grid-cols-3">
          <FormField label="GSTIN" htmlFor="gstin" error={errors.gstin} hint="Leave empty if unregistered">
            <input {...bind('gstin')} maxLength={15} className={`${inputClass} font-mono uppercase`} />
          </FormField>
          <FormField label="Place of supply (state)" htmlFor="stateCode" required error={errors.stateCode}>
            <StateSelect {...bind('stateCode')} />
          </FormField>
          <FormField label="Payment terms (days)" htmlFor="paymentTermsDays" required
            error={errors.paymentTermsDays}>
            <input {...bind('paymentTermsDays')} type="number" min={0} max={365} className={inputClass} />
          </FormField>
        </div>
      </FormSection>

      <FormSection title="Billing address">
        <div className="grid gap-4 sm:grid-cols-2">
          <FormField label="Address line 1" htmlFor="billingAddressLine1" error={errors.billingAddressLine1}>
            <input {...bind('billingAddressLine1')} maxLength={200} className={inputClass} />
          </FormField>
          <FormField label="Address line 2" htmlFor="billingAddressLine2" error={errors.billingAddressLine2}>
            <input {...bind('billingAddressLine2')} maxLength={200} className={inputClass} />
          </FormField>
          <FormField label="City" htmlFor="billingCity" error={errors.billingCity}>
            <input {...bind('billingCity')} maxLength={100} className={inputClass} />
          </FormField>
          <FormField label="PIN code" htmlFor="billingPostalCode" error={errors.billingPostalCode}>
            <input {...bind('billingPostalCode')} inputMode="numeric" maxLength={6} className={inputClass} />
          </FormField>
        </div>
      </FormSection>
    </RecordFormLayout>
  )
}
