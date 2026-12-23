import { createVendor, deleteVendor, getVendor, setVendorActive, updateVendor } from '../../api/vendors'
import { validateContact } from '../../utils/validation'

// Field names match the backend's VendorRequest.
export const EMPTY_VENDOR = {
  displayName: '',
  companyName: '',
  contactPerson: '',
  email: '',
  phone: '',
  gstin: '',
  stateCode: '',
  addressLine1: '',
  addressLine2: '',
  city: '',
  postalCode: '',
  paymentTermsDays: '0',
}

/** Quick browser checks; the backend checks everything again. */
export function validateVendor(values) {
  return validateContact(values, { postalCodeField: 'postalCode' })
}

export const vendorApi = {
  get: getVendor,
  create: createVendor,
  update: updateVendor,
  setActive: setVendorActive,
  remove: deleteVendor,
}
