import { createCustomer, deleteCustomer, getCustomer, setCustomerActive, updateCustomer } from '../../api/customers'
import { validateContact } from '../../utils/validation'

export const EMPTY_CUSTOMER = {
  customerType: 'BUSINESS',
  displayName: '',
  companyName: '',
  email: '',
  phone: '',
  gstin: '',
  stateCode: '',
  billingAddressLine1: '',
  billingAddressLine2: '',
  billingCity: '',
  billingPostalCode: '',
  paymentTermsDays: '0',
}

/** Quick browser checks; the backend checks everything again. */
export function validateCustomer(values) {
  return validateContact(values, { postalCodeField: 'billingPostalCode' })
}

/** The API calls useRecordForm needs, under the names it expects. */
export const customerApi = {
  get: getCustomer,
  create: createCustomer,
  update: updateCustomer,
  setActive: setCustomerActive,
  remove: deleteCustomer,
}
