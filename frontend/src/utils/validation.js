// Field checks shared by the customer and vendor forms.
// Messages use the same wording as the backend's Bean Validation messages.

const PATTERNS = {
  email: /^[^\s@]+@[^\s@]+\.[^\s@]+$/,
  phone: /^[0-9+()\- ]{7,20}$/,
  gstin: /^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$/i,
  pin: /^[0-9]{6}$/,
  wholeNumber: /^[0-9]+$/,
}

/**
 * Checks the fields every contact (customer or vendor) has.
 * `postalCodeField` names the PIN field, which differs between the two forms.
 * Returns { fieldName: message } for every invalid field.
 */
export function validateContact(values, { postalCodeField }) {
  const errors = {}
  const text = (key) => (values[key] ?? '').trim()

  if (!text('displayName')) errors.displayName = 'must not be blank'
  if (text('email') && !PATTERNS.email.test(text('email'))) errors.email = 'must be a well-formed email address'
  if (text('phone') && !PATTERNS.phone.test(text('phone'))) {
    errors.phone = 'must be 7-20 characters: digits, spaces, +, -, ( )'
  }
  if (text('gstin') && !PATTERNS.gstin.test(text('gstin'))) {
    errors.gstin = 'must be a valid 15-character GSTIN'
  } else if (text('gstin') && values.stateCode && !text('gstin').startsWith(values.stateCode)) {
    // A GSTIN's first two digits are its state code (same rule as the backend's @GstinMatchesState).
    errors.gstin = `must start with the selected state's code (${values.stateCode})`
  }
  if (!values.stateCode) errors.stateCode = 'must not be blank'
  if (text(postalCodeField) && !PATTERNS.pin.test(text(postalCodeField))) {
    errors[postalCodeField] = 'must be a 6-digit PIN code'
  }

  const terms = text('paymentTermsDays')
  if (!PATTERNS.wholeNumber.test(terms) || Number(terms) > 365) {
    errors.paymentTermsDays = 'must be a whole number from 0 to 365'
  }
  return errors
}

/** Contact form values -> request body: the backend expects payment terms as a number. */
export function toContactRequest(values) {
  return { ...values, paymentTermsDays: Number(values.paymentTermsDays) }
}

/** API response -> form values. Inputs need strings, never null. */
export function toFormValues(record, emptyValues) {
  const values = { ...emptyValues }
  for (const key of Object.keys(values)) {
    const value = record[key]
    values[key] = value === null || value === undefined ? '' : String(value)
  }
  return values
}
