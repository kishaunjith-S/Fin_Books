// Form logic kept apart from the JSX: empty values, conversions and validation.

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

/** API response -> form values. Inputs need strings, never null. */
export function toFormValues(customer) {
  const values = { ...EMPTY_CUSTOMER }
  for (const key of Object.keys(values)) {
    const value = customer[key]
    values[key] = value === null || value === undefined ? '' : String(value)
  }
  return values
}

/** Form values -> request body. The backend trims text and turns "" into NULL. */
export function toRequestBody(values) {
  return { ...values, paymentTermsDays: Number(values.paymentTermsDays) }
}

const PATTERNS = {
  email: /^[^\s@]+@[^\s@]+\.[^\s@]+$/,
  phone: /^[0-9+()\- ]{7,20}$/,
  gstin: /^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$/i,
  pin: /^[0-9]{6}$/,
}

/**
 * Quick checks in the browser, so obvious mistakes are shown without a round trip.
 * The backend checks everything again: this is for convenience, not security.
 * Returns { fieldName: message } for every invalid field.
 */
export function validateCustomer(values) {
  const errors = {}
  const text = (key) => values[key].trim()

  if (!text('displayName')) errors.displayName = 'must not be blank'
  if (text('email') && !PATTERNS.email.test(text('email'))) errors.email = 'must be a well-formed email address'
  if (text('phone') && !PATTERNS.phone.test(text('phone'))) {
    errors.phone = 'must be 7-20 characters: digits, spaces, +, -, ( )'
  }
  if (text('gstin') && !PATTERNS.gstin.test(text('gstin'))) errors.gstin = 'must be a valid 15-character GSTIN'
  if (!values.stateCode) errors.stateCode = 'must not be blank'
  if (text('billingPostalCode') && !PATTERNS.pin.test(text('billingPostalCode'))) {
    errors.billingPostalCode = 'must be a 6-digit PIN code'
  }

  const terms = text('paymentTermsDays')
  if (!/^[0-9]+$/.test(terms) || Number(terms) > 365) {
    errors.paymentTermsDays = 'must be a whole number from 0 to 365'
  }
  return errors
}
