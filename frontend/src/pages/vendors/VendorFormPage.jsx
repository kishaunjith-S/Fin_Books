import { useParams } from 'react-router'
import FormField, { inputClass } from '../../components/form/FormField'
import RecordFormLayout, { FormSection } from '../../components/form/RecordFormLayout'
import StateSelect from '../../components/form/StateSelect'
import useRecordForm from '../../hooks/useRecordForm'
import { toContactRequest } from '../../utils/validation'
import { EMPTY_VENDOR, validateVendor, vendorApi } from './vendorForm'

/** /vendors/new and /vendors/:id share one form (see CustomerFormPage for why the key). */
export default function VendorFormPage() {
  const { id } = useParams()
  return <VendorForm key={id ?? 'new'} id={id} />
}

function VendorForm({ id }) {
  const form = useRecordForm({
    id,
    emptyValues: EMPTY_VENDOR,
    validate: validateVendor,
    api: vendorApi,
    listPath: '/vendors',
    toRequest: toContactRequest,
  })
  const { fieldErrors: errors, bind } = form

  return (
    <RecordFormLayout form={form} listPath="/vendors" listLabel="Vendors" newTitle="New vendor"
      createLabel="Create vendor">
      <FormSection title="Basic details">
        <div className="grid gap-4 sm:grid-cols-2">
          <FormField label="Display name" htmlFor="displayName" required error={errors.displayName}
            hint="The name shown on bills and lists">
            <input {...bind('displayName')} maxLength={150} className={inputClass} />
          </FormField>
          <FormField label="Company name" htmlFor="companyName" error={errors.companyName}>
            <input {...bind('companyName')} maxLength={150} className={inputClass} />
          </FormField>
          <FormField label="Contact person" htmlFor="contactPerson" error={errors.contactPerson}
            hint="Who you deal with at this vendor">
            <input {...bind('contactPerson')} maxLength={100} className={inputClass} />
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
          <FormField label="Vendor's state" htmlFor="stateCode" required error={errors.stateCode}
            hint="Decides IGST vs CGST + SGST on purchases">
            <StateSelect {...bind('stateCode')} />
          </FormField>
          <FormField label="Payment terms (days)" htmlFor="paymentTermsDays" required
            error={errors.paymentTermsDays} hint="Days you have to pay their bills">
            <input {...bind('paymentTermsDays')} type="number" min={0} max={365} className={inputClass} />
          </FormField>
        </div>
      </FormSection>

      <FormSection title="Address">
        <div className="grid gap-4 sm:grid-cols-2">
          <FormField label="Address line 1" htmlFor="addressLine1" error={errors.addressLine1}>
            <input {...bind('addressLine1')} maxLength={200} className={inputClass} />
          </FormField>
          <FormField label="Address line 2" htmlFor="addressLine2" error={errors.addressLine2}>
            <input {...bind('addressLine2')} maxLength={200} className={inputClass} />
          </FormField>
          <FormField label="City" htmlFor="city" error={errors.city}>
            <input {...bind('city')} maxLength={100} className={inputClass} />
          </FormField>
          <FormField label="PIN code" htmlFor="postalCode" error={errors.postalCode}>
            <input {...bind('postalCode')} inputMode="numeric" maxLength={6} className={inputClass} />
          </FormField>
        </div>
      </FormSection>
    </RecordFormLayout>
  )
}
