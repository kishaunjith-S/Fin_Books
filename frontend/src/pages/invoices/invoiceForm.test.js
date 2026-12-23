import { describe, expect, it } from 'vitest'
import { applyCustomer, applyInvoiceDate, applyItem, newInvoice, newLine, toInvoiceRequest, validateInvoice } from './invoiceForm'
import { isOverdue } from './invoiceStatus'

const ACME = { id: 75, displayName: 'Acme Private Limited', stateCode: '29', paymentTermsDays: 45 }
const PEN = { id: 5, name: 'Ball Pen', description: null, hsnSacCode: '9608', unit: 'pcs', sellingPrice: 12.5, gstRate: 18 }

const values = (overrides) => ({ ...newInvoice(), invoiceDate: '2026-12-23', ...overrides })

describe('invoice form', () => {
  it('names line errors like the backend does, by position', () => {
    const errors = validateInvoice(values({
      customerId: '75',
      lines: [{ ...newLine(), name: 'Courier', unitPrice: '250' }, { ...newLine(), quantity: '0' }],
    }))

    expect(errors).toEqual({
      'lines[1].quantity': 'must be more than 0, with up to 3 decimals',
      'lines[1].name': 'choose an item or enter a name',
      'lines[1].unitPrice': 'is required',
    })
  })

  it('a line with an item needs no name or price of its own (the backend copies them)', () => {
    const line = { ...newLine(), itemId: '5' }
    expect(validateInvoice(values({ customerId: '75', lines: [line] }))).toEqual({})
  })

  it('choosing an item copies its details; choosing one-off keeps what was typed', () => {
    const filled = applyItem(newLine(), PEN)
    expect(filled).toMatchObject({ itemId: '5', name: 'Ball Pen', hsnSacCode: '9608', unit: 'pcs', unitPrice: '12.5', gstRate: '18' })
    expect(applyItem(filled, undefined)).toMatchObject({ itemId: '', name: 'Ball Pen' })
  })

  it('choosing a customer fills the place of supply and the due date from their terms', () => {
    expect(applyCustomer(values(), ACME)).toMatchObject({ customerId: '75', placeOfSupply: '29', dueDate: '2027-02-06' })
  })

  it('a new invoice date moves an automatic due date, but never one the user typed', () => {
    const automatic = applyCustomer(values(), ACME)
    expect(applyInvoiceDate(automatic, '2027-01-01', ACME).dueDate).toBe('2027-02-15')

    const typed = { ...automatic, dueDate: '2027-01-31' }
    expect(applyInvoiceDate(typed, '2027-01-01', ACME).dueDate).toBe('2027-01-31')
  })

  it('sends money and quantities as text, and empty optional fields as null', () => {
    const request = toInvoiceRequest(values({
      customerId: '75',
      lines: [{ ...newLine(), name: ' Courier ', quantity: '2.5', unitPrice: '0.10' }],
    }))

    expect(request).toEqual({
      customerId: 75,
      invoiceDate: '2026-12-23',
      dueDate: null,
      placeOfSupply: null,
      notes: null,
      lines: [{ itemId: null, name: 'Courier', description: null, hsnSacCode: null, unit: null,
        quantity: '2.5', unitPrice: '0.10', gstRate: '18' }],
    })
  })

  it('an invoice is overdue only while money is owed after the due date', () => {
    const today = '2026-12-23'
    expect(isOverdue({ status: 'ISSUED', dueDate: '2026-12-22' }, today)).toBe(true)
    expect(isOverdue({ status: 'ISSUED', dueDate: '2026-12-23' }, today)).toBe(false) // due today
    expect(isOverdue({ status: 'PAID', dueDate: '2026-12-01' }, today)).toBe(false)
    expect(isOverdue({ status: 'VOID', dueDate: '2026-12-01' }, today)).toBe(false)
    expect(isOverdue({ status: 'DRAFT', dueDate: '2026-12-01' }, today)).toBe(false)
  })
})
