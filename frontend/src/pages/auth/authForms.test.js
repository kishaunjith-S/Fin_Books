import { describe, expect, it } from 'vitest'
import { emptySignup, toSignupRequest, validateSignup } from './authForms'

const valid = {
  ...emptySignup,
  organizationName: 'Rao Traders',
  stateCode: '29',
  fullName: 'Asha Rao',
  email: 'asha@example.com',
  password: 'correct horse battery',
  confirmPassword: 'correct horse battery',
}

describe('validateSignup', () => {
  it('accepts a complete form', () => {
    expect(validateSignup(valid)).toEqual({})
  })

  it('needs the required fields', () => {
    expect(Object.keys(validateSignup(emptySignup)).sort()).toEqual(
      ['email', 'fullName', 'organizationName', 'password', 'stateCode'].sort(),
    )
  })

  it('needs 12 to 64 characters of password, not the email, typed twice', () => {
    expect(validateSignup({ ...valid, password: 'short', confirmPassword: 'short' }).password).toBe(
      'must be 12 to 64 characters',
    )
    expect(validateSignup({ ...valid, password: 'x'.repeat(65), confirmPassword: 'x'.repeat(65) }).password).toBe(
      'must be 12 to 64 characters',
    )
    const sameAsEmail = 'ASHA@example.com'
    expect(validateSignup({ ...valid, password: sameAsEmail, confirmPassword: sameAsEmail }).password).toBe(
      'must not be the same as the email',
    )
    expect(validateSignup({ ...valid, confirmPassword: 'something else' }).confirmPassword).toBe(
      'does not match the password',
    )
  })

  it('checks the GSTIN format and that it matches the state', () => {
    expect(validateSignup({ ...valid, gstin: 'ABC' }).gstin).toBe('must be a valid 15-character GSTIN')
    expect(validateSignup({ ...valid, gstin: '27AAACB1234M1Z2' }).gstin).toContain('(29)')
    expect(validateSignup({ ...valid, gstin: '29aaacb1234m1z2' })).toEqual({})
  })
})

describe('toSignupRequest', () => {
  it('leaves out the confirmation and tidies the text', () => {
    const request = toSignupRequest({ ...valid, organizationName: ' Rao Traders ', gstin: '29aaacb1234m1z2' })
    expect(request).toEqual({
      organizationName: 'Rao Traders',
      stateCode: '29',
      gstin: '29AAACB1234M1Z2',
      fullName: 'Asha Rao',
      email: 'asha@example.com',
      password: 'correct horse battery',
    })
  })
})
