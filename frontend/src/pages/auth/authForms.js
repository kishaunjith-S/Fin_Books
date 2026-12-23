// Field checks for the login and sign-up forms. Same rules and wording as the backend
// (SignupRequest / LoginRequest), which checks again: these only save a round trip.

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
const GSTIN = /^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$/i
export const MIN_PASSWORD_LENGTH = 12
export const MAX_PASSWORD_LENGTH = 64

export const emptySignup = {
  organizationName: '',
  stateCode: '',
  gstin: '',
  fullName: '',
  email: '',
  password: '',
  confirmPassword: '',
}

export function validateLogin({ email, password }) {
  const errors = {}
  if (!email.trim()) errors.email = 'must not be blank'
  if (!password) errors.password = 'must not be blank'
  return errors
}

export function validateSignup(values) {
  const errors = {}
  const text = (key) => (values[key] ?? '').trim()

  if (!text('organizationName')) errors.organizationName = 'must not be blank'
  if (!values.stateCode) errors.stateCode = 'must not be blank'
  if (text('gstin') && !GSTIN.test(text('gstin'))) {
    errors.gstin = 'must be a valid 15-character GSTIN'
  } else if (text('gstin') && values.stateCode && !text('gstin').startsWith(values.stateCode)) {
    errors.gstin = `must start with the selected state's code (${values.stateCode})`
  }
  if (!text('fullName')) errors.fullName = 'must not be blank'
  if (!text('email')) errors.email = 'must not be blank'
  else if (!EMAIL.test(text('email'))) errors.email = 'must be a well-formed email address'

  const { password = '', confirmPassword = '' } = values
  if (password.length < MIN_PASSWORD_LENGTH || password.length > MAX_PASSWORD_LENGTH) {
    errors.password = `must be ${MIN_PASSWORD_LENGTH} to ${MAX_PASSWORD_LENGTH} characters`
  } else if (password.trim().toLowerCase() === text('email').toLowerCase()) {
    errors.password = 'must not be the same as the email'
  }
  if (!errors.password && confirmPassword !== password) errors.confirmPassword = 'does not match the password'
  return errors
}

/** The request body: confirmPassword stays in the browser. */
export function toSignupRequest(values) {
  return {
    organizationName: values.organizationName.trim(),
    stateCode: values.stateCode,
    gstin: values.gstin.trim().toUpperCase(),
    fullName: values.fullName.trim(),
    email: values.email.trim(),
    password: values.password,
  }
}

/** The message to show for a failed login or sign-up. */
export function authErrorMessage(err) {
  const data = err?.response?.data
  if (data?.fieldErrors) return 'Please fix the highlighted fields.'
  if (data?.detail) return data.detail
  return 'Could not reach the server. Please try again.'
}
