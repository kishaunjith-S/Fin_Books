import { describe, expect, it } from 'vitest'
import {
  allocatedPaise,
  applyOldestFirst,
  fromPaise,
  newPayment,
  toPaise,
  toPaymentRequest,
  validatePayment,
} from './paymentForm'

// Two unpaid invoices of one customer, oldest first. balanceDue comes from JSON as a number.
const INVOICES = [
  { id: 12, invoiceNumber: 'INV-000001', balanceDue: 1475 },
  { id: 15, invoiceNumber: 'INV-000004', balanceDue: 250.5 },
]

const values = (overrides) => ({ ...newPayment(), customerId: '75', paymentDate: '2026-12-01', ...overrides })

describe('payment form', () => {
  it('counts money in whole paise, so decimals add up exactly', () => {
    expect(toPaise('12.5')).toBe(1250)
    expect(toPaise('0.10')).toBe(10)
    expect(fromPaise(1250)).toBe('12.50')
    expect(fromPaise(5)).toBe('0.05')
    // 0.1 + 0.2 is 0.30000000000000004 in JavaScript numbers, but exact in paise:
    expect(allocatedPaise({ 1: '0.1', 2: '0.2' })).toBe(toPaise('0.3'))
  })

  it('applies the amount to the oldest invoices first, each up to its balance', () => {
    expect(applyOldestFirst('1600', INVOICES)).toEqual({ 12: '1475.00', 15: '125.00' })
    expect(applyOldestFirst('1000', INVOICES)).toEqual({ 12: '1000.00' })
    expect(applyOldestFirst('5000', INVOICES)).toEqual({ 12: '1475.00', 15: '250.50' }) // the rest stays unapplied
    expect(applyOldestFirst('abc', INVOICES)).toEqual({})
  })

  it('needs the shares to add up to the amount', () => {
    const errors = validatePayment(values({ amount: '1600', shares: { 12: '1475' } }), INVOICES)
    expect(errors).toEqual({ shares: 'the amounts applied must add up to the payment amount' })

    expect(validatePayment(values({ amount: '1600', shares: { 12: '1475', 15: '125' } }), INVOICES)).toEqual({})
  })

  it('refuses a share above the balance, a future date, and a payment applied nowhere', () => {
    expect(validatePayment(values({ amount: '300', shares: { 15: '300' } }), INVOICES))
      .toMatchObject({ 'shares.15': 'is more than the balance due' })
    expect(validatePayment(values({ amount: '10', paymentDate: '2999-01-01', shares: { 12: '10' } }), INVOICES))
      .toEqual({ paymentDate: 'cannot be in the future' })
    expect(validatePayment(values({ amount: '10' }), INVOICES))
      .toEqual({ shares: 'apply the payment to at least one invoice' })
  })

  it('sends money as text and leaves out empty shares', () => {
    expect(toPaymentRequest(values({
      amount: '1600.00', mode: 'UPI', reference: ' UTR9 ', shares: { 12: '1475.00', 15: '125', 20: '' },
    }))).toEqual({
      customerId: 75,
      paymentDate: '2026-12-01',
      amount: '1600.00',
      mode: 'UPI',
      reference: 'UTR9',
      notes: null,
      allocations: [{ invoiceId: 12, amount: '1475.00' }, { invoiceId: 15, amount: '125' }],
    })
  })
})
