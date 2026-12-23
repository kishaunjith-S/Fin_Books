import { useParams } from 'react-router'
import FormField, { inputClass } from '../../components/form/FormField'
import RecordFormLayout, { FormSection } from '../../components/form/RecordFormLayout'
import { GST_RATES } from '../../constants/gstRates'
import useRecordForm from '../../hooks/useRecordForm'
import { EMPTY_ITEM, itemApi, toItemRequest, validateItem } from './itemForm'

const ITEM_TYPES = [
  ['GOODS', 'Goods'],
  ['SERVICE', 'Service'],
]

/** /items/new and /items/:id share one form (see CustomerFormPage for why the key). */
export default function ItemFormPage() {
  const { id } = useParams()
  return <ItemForm key={id ?? 'new'} id={id} />
}

function ItemForm({ id }) {
  const form = useRecordForm({
    id,
    emptyValues: EMPTY_ITEM,
    validate: validateItem,
    api: itemApi,
    listPath: '/items',
    toRequest: toItemRequest,
    nameOf: (item) => item.name,
  })
  const { values, fieldErrors: errors, bind, handleChange } = form
  const isService = values.itemType === 'SERVICE'

  // An item saved with a rate that is no longer in the list (e.g. an old 12%) still shows it.
  const rates = GST_RATES.includes(values.gstRate) ? GST_RATES : [...GST_RATES, values.gstRate]

  return (
    <RecordFormLayout form={form} listPath="/items" listLabel="Items" newTitle="New item" createLabel="Create item">
      <FormSection title="Basic details">
        <fieldset className="mb-4">
          <legend className="mb-1 text-sm font-medium text-slate-700">Item type</legend>
          <div className="flex gap-5 text-sm">
            {ITEM_TYPES.map(([value, label]) => (
              <label key={value} className="flex items-center gap-2">
                <input
                  type="radio"
                  name="itemType"
                  value={value}
                  checked={values.itemType === value}
                  onChange={() => handleChange('itemType', value)}
                />
                {label}
              </label>
            ))}
          </div>
        </fieldset>

        <div className="grid gap-4 sm:grid-cols-2">
          <FormField label="Name" htmlFor="name" required error={errors.name} hint="Shown on invoice lines">
            <input {...bind('name')} maxLength={150} className={inputClass} />
          </FormField>
          <FormField label="SKU" htmlFor="sku" error={errors.sku} hint="Your own product code (optional)">
            <input {...bind('sku')} maxLength={50} className={inputClass} />
          </FormField>
          <FormField label="Unit" htmlFor="unit" error={errors.unit} hint={isService ? 'e.g. hrs, project' : 'e.g. pcs, kg, box'}>
            <input {...bind('unit')} maxLength={20} className={inputClass} />
          </FormField>
          <FormField label="Description" htmlFor="description" error={errors.description}
            hint="Default text for the invoice line">
            <textarea {...bind('description')} maxLength={500} rows={2} className={inputClass} />
          </FormField>
        </div>
      </FormSection>

      <FormSection title="Price and tax">
        <div className="grid gap-4 sm:grid-cols-3">
          <FormField label="Selling price (₹)" htmlFor="sellingPrice" required error={errors.sellingPrice}
            hint="Before GST">
            <input {...bind('sellingPrice')} inputMode="decimal" placeholder="0.00" className={inputClass} />
          </FormField>
          <FormField label="GST rate" htmlFor="gstRate" required error={errors.gstRate}>
            <select {...bind('gstRate')} className={inputClass}>
              {rates.map((rate) => (
                <option key={rate} value={rate}>
                  {rate}%
                </option>
              ))}
            </select>
          </FormField>
          <FormField label={isService ? 'SAC code' : 'HSN code'} htmlFor="hsnSacCode" error={errors.hsnSacCode}
            hint={isService ? 'Starts with 99, e.g. 998314' : '4, 6 or 8 digits'}>
            <input {...bind('hsnSacCode')} inputMode="numeric" maxLength={8} className={`${inputClass} font-mono`} />
          </FormField>
        </div>
      </FormSection>
    </RecordFormLayout>
  )
}
