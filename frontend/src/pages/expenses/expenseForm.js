import { createExpense, deleteExpense, getExpense, updateExpense } from '../../api/expenses'
import { todayIso } from '../../utils/dates'

// Field names match the backend's ExpenseRequest. Ids are text here, as <select> values are.
export function newExpense() {
  return {
    expenseDate: todayIso(),
    categoryId: '',
    vendorId: '',
    description: '',
    amount: '',
    gstRate: '18',
    mode: 'BANK_TRANSFER',
    reference: '',
    notes: '',
  }
}

// Up to 13 digits before the point and 2 after: NUMERIC(15,2).
const MONEY = /^[0-9]{1,13}(\.[0-9]{1,2})?$/

/** Only a vendor with a GSTIN can charge GST (the backend's rule; shown in the form). */
export function chargesGst(vendor) {
  return Boolean(vendor?.gstin)
}

const isPositiveAmount = (text) => MONEY.test(text) && Number(text) > 0

/** Quick browser checks; the backend checks everything again. */
export function validateExpense(values) {
  const errors = {}
  const text = (key) => (values[key] ?? '').trim()

  if (!values.expenseDate) errors.expenseDate = 'is required'
  else if (values.expenseDate > todayIso()) errors.expenseDate = 'cannot be in the future'
  if (!values.categoryId) errors.categoryId = 'choose a category'
  if (!isPositiveAmount(text('amount'))) errors.amount = 'must be an amount like 1250 or 1250.50'
  if (text('description').length > 200) errors.description = 'must be at most 200 characters'
  if (text('reference').length > 50) errors.reference = 'must be at most 50 characters'
  if (text('notes').length > 500) errors.notes = 'must be at most 500 characters'
  return errors
}

const orNull = (text) => (text.trim() === '' ? null : text.trim())

/** Form values -> ExpenseRequest. Money stays text, so it reaches BigDecimal exactly. */
export function toExpenseRequest(values) {
  return {
    expenseDate: values.expenseDate,
    categoryId: Number(values.categoryId),
    vendorId: values.vendorId ? Number(values.vendorId) : null,
    description: orNull(values.description),
    amount: values.amount.trim(),
    gstRate: values.gstRate,
    mode: values.mode,
    reference: orNull(values.reference),
    notes: orNull(values.notes),
  }
}

/** What the tax preview needs, or null while the amount is not a valid amount yet. */
export function toTaxRequest(values) {
  const amount = values.amount.trim()
  if (!isPositiveAmount(amount)) return null
  return { vendorId: values.vendorId ? Number(values.vendorId) : null, amount, gstRate: values.gstRate }
}

/** The name shown in the title and in "Saved ..." messages. */
export function expenseName(expense) {
  return expense.description ?? `${expense.categoryName} expense`
}

export const expenseApi = {
  get: getExpense,
  create: createExpense,
  update: updateExpense,
  remove: deleteExpense,
}
