import { describe, expect, it } from 'vitest'
import { chargesGst, expenseName, newExpense, toExpenseRequest, toTaxRequest, validateExpense } from './expenseForm'

const values = (overrides) => ({ ...newExpense(), expenseDate: '2026-12-01', categoryId: '3', amount: '1000', ...overrides })

describe('expense form', () => {
  it('needs a date that is not in the future, a category and a positive amount', () => {
    expect(validateExpense(values())).toEqual({})
    expect(validateExpense(values({ expenseDate: '2999-01-01', categoryId: '', amount: '0' }))).toEqual({
      expenseDate: 'cannot be in the future',
      categoryId: 'choose a category',
      amount: 'must be an amount like 1250 or 1250.50',
    })
    expect(validateExpense(values({ amount: '12.345' })).amount).toBeDefined()
  })

  it('only a vendor with a GSTIN charges GST', () => {
    expect(chargesGst({ gstin: '29ABCDE1234F1Z5' })).toBe(true)
    expect(chargesGst({ gstin: null })).toBe(false)
    expect(chargesGst(undefined)).toBe(false)
  })

  it('sends money as text, ids as numbers and blank text as null', () => {
    expect(toExpenseRequest(values({ vendorId: '8', description: ' Laptop ', reference: ' ' }))).toEqual({
      expenseDate: '2026-12-01',
      categoryId: 3,
      vendorId: 8,
      description: 'Laptop',
      amount: '1000',
      gstRate: '18',
      mode: 'BANK_TRANSFER',
      reference: null,
      notes: null,
    })
    expect(toExpenseRequest(values()).vendorId).toBeNull()
  })

  it('asks for a tax preview only once the amount is valid', () => {
    expect(toTaxRequest(values({ amount: '' }))).toBeNull()
    expect(toTaxRequest(values({ amount: '12.' }))).toBeNull()
    expect(toTaxRequest(values({ vendorId: '8', amount: ' 99.5 ' }))).toEqual({ vendorId: 8, amount: '99.5', gstRate: '18' })
  })

  it('names an expense by its description, or its category', () => {
    expect(expenseName({ description: 'Laptop', categoryName: 'Office supplies' })).toBe('Laptop')
    expect(expenseName({ description: null, categoryName: 'Travel' })).toBe('Travel expense')
  })
})
