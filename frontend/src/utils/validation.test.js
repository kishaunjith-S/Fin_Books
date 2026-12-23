import { describe, expect, it } from 'vitest'
import { toFormValues, validateContact } from './validation'

const valid = {
  displayName: 'SteelCo',
  email: 'sales@steelco.in',
  phone: '+91 98450 12345',
  gstin: '27abcde1234f1z5',
  stateCode: '27',
  postalCode: '411019',
  paymentTermsDays: '15',
}

describe('validateContact', () => {
  it('accepts a valid contact, with a lower-case GSTIN', () => {
    expect(validateContact(valid, { postalCodeField: 'postalCode' })).toEqual({})
  })

  it("needs the GSTIN to start with the selected state's code", () => {
    const errors = validateContact({ ...valid, stateCode: '29' }, { postalCodeField: 'postalCode' })
    expect(errors).toEqual({ gstin: "must start with the selected state's code (29)" })
  })

  it('treats empty optional fields as valid', () => {
    const minimal = { displayName: 'A', email: '', phone: '', gstin: '', stateCode: '29', postalCode: '', paymentTermsDays: '0' }
    expect(validateContact(minimal, { postalCodeField: 'postalCode' })).toEqual({})
  })

  it('reports every invalid field with the backend wording', () => {
    const errors = validateContact(
      { displayName: '   ', email: 'not-an-email', phone: '12', gstin: 'ABC', stateCode: '', postalCode: '12', paymentTermsDays: '400' },
      { postalCodeField: 'postalCode' },
    )
    expect(errors).toEqual({
      displayName: 'must not be blank',
      email: 'must be a well-formed email address',
      phone: 'must be 7-20 characters: digits, spaces, +, -, ( )',
      gstin: 'must be a valid 15-character GSTIN',
      stateCode: 'must not be blank',
      postalCode: 'must be a 6-digit PIN code',
      paymentTermsDays: 'must be a whole number from 0 to 365',
    })
  })

  it('rejects negative and decimal payment terms', () => {
    for (const terms of ['-1', '2.5', '']) {
      const errors = validateContact({ ...valid, paymentTermsDays: terms }, { postalCodeField: 'postalCode' })
      expect(errors.paymentTermsDays).toBeDefined()
    }
  })

  it('reports the PIN error under the field name the form uses', () => {
    const errors = validateContact({ ...valid, billingPostalCode: '1' }, { postalCodeField: 'billingPostalCode' })
    expect(errors).toEqual({ billingPostalCode: 'must be a 6-digit PIN code' })
  })
})

describe('toFormValues', () => {
  it('turns nulls into empty strings, numbers into strings, and ignores unknown keys', () => {
    const empty = { displayName: '', email: '', paymentTermsDays: '0' }
    const record = { id: 7, displayName: 'SteelCo', email: null, paymentTermsDays: 15 }
    expect(toFormValues(record, empty)).toEqual({ displayName: 'SteelCo', email: '', paymentTermsDays: '15' })
  })
})
