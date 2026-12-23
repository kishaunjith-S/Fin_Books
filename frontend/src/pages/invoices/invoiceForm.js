import { addDays, todayIso } from '../../utils/dates'

// Form values are strings (what inputs hold), like the other forms.
// Errors use the backend's own names, e.g. "lines[1].quantity", so a 400 from the server
// and a check done here land on the same input.

const MONEY = /^[0-9]{1,13}(\.[0-9]{1,2})?$/
const QUANTITY = /^[0-9]{1,9}(\.[0-9]{1,3})?$/
const HSN_SAC = /^[0-9]{4}([0-9]{2}){0,2}$/

// React needs a stable key per line row; ids do not exist before saving.
let nextLineKey = 1

export function newLine() {
  return {
    key: nextLineKey++,
    itemId: '',
    name: '',
    description: '',
    hsnSacCode: '',
    unit: '',
    quantity: '1',
    unitPrice: '',
    gstRate: '18',
  }
}

export function newInvoice() {
  return { customerId: '', invoiceDate: todayIso(), dueDate: '', placeOfSupply: '', notes: '', lines: [newLine()] }
}

/** 18 -> "18", 12.5 -> "12.5", null -> "". JSON numbers become the strings inputs hold. */
function text(value) {
  return value === null || value === undefined ? '' : String(value)
}

/** A saved draft (InvoiceResponse) -> form values. */
export function fromInvoice(invoice) {
  return {
    customerId: text(invoice.customerId),
    invoiceDate: invoice.invoiceDate,
    dueDate: text(invoice.dueDate),
    placeOfSupply: text(invoice.placeOfSupply),
    notes: text(invoice.notes),
    lines: invoice.lines.map((line) => ({
      key: nextLineKey++,
      itemId: text(line.itemId),
      name: text(line.name),
      description: text(line.description),
      hsnSacCode: text(line.hsnSacCode),
      unit: text(line.unit),
      quantity: text(line.quantity),
      unitPrice: text(line.unitPrice),
      gstRate: text(line.gstRate),
    })),
  }
}

/**
 * Choosing an item copies its details into the line, where they can still be changed for
 * this invoice only. Choosing "one-off line" clears the link but keeps what was typed.
 */
export function applyItem(line, item) {
  if (!item) return { ...line, itemId: '' }
  return {
    ...line,
    itemId: String(item.id),
    name: item.name,
    description: text(item.description),
    hsnSacCode: text(item.hsnSacCode),
    unit: text(item.unit),
    unitPrice: text(item.sellingPrice),
    gstRate: text(item.gstRate),
  }
}

/** Choosing a customer fills the place of supply (their state) and the due date (their terms). */
export function applyCustomer(values, customer) {
  if (!customer) return { ...values, customerId: '' }
  return {
    ...values,
    customerId: String(customer.id),
    placeOfSupply: customer.stateCode ?? '',
    dueDate: values.invoiceDate ? addDays(values.invoiceDate, customer.paymentTermsDays) : values.dueDate,
  }
}

/**
 * A new invoice date moves the due date with it, but only if the due date is still the one
 * the customer's terms gave (so a date the user typed is never overwritten).
 */
export function applyInvoiceDate(values, invoiceDate, customer) {
  const next = { ...values, invoiceDate }
  if (customer && values.invoiceDate && invoiceDate &&
      values.dueDate === addDays(values.invoiceDate, customer.paymentTermsDays)) {
    next.dueDate = addDays(invoiceDate, customer.paymentTermsDays)
  }
  return next
}

/** values -> { "customerId": "...", "lines[0].quantity": "...", ... }. Empty means valid. */
export function validateInvoice(values) {
  const errors = {}
  if (!values.customerId) errors.customerId = 'choose a customer'
  if (!values.invoiceDate) errors.invoiceDate = 'is required'
  if (values.invoiceDate && values.dueDate && values.dueDate < values.invoiceDate) {
    errors.dueDate = 'cannot be before the invoice date'
  }
  if (values.notes.length > 1000) errors.notes = 'must be at most 1000 characters'
  if (values.lines.length === 0) errors.lines = 'add at least one line'

  values.lines.forEach((line, index) => {
    const at = (field) => `lines[${index}].${field}`
    const quantity = line.quantity.trim()
    if (!quantity) errors[at('quantity')] = 'is required'
    else if (!QUANTITY.test(quantity) || Number(quantity) === 0) {
      errors[at('quantity')] = 'must be more than 0, with up to 3 decimals'
    }

    if (!line.itemId && !line.name.trim()) errors[at('name')] = 'choose an item or enter a name'

    const price = line.unitPrice.trim()
    if (!price && !line.itemId) errors[at('unitPrice')] = 'is required'
    else if (price && !MONEY.test(price)) errors[at('unitPrice')] = 'must be an amount like 1250 or 1250.50'

    if (line.hsnSacCode.trim() && !HSN_SAC.test(line.hsnSacCode.trim())) {
      errors[at('hsnSacCode')] = 'must be 4, 6 or 8 digits'
    }
  })
  return errors
}

const orNull = (value) => (value.trim() === '' ? null : value.trim())

/**
 * Form values -> InvoiceRequest. Money and quantities stay text ("12.50"), so they reach
 * the backend's BigDecimal exactly, never as a rounded JavaScript number.
 */
export function toInvoiceRequest(values) {
  return {
    customerId: Number(values.customerId),
    invoiceDate: values.invoiceDate,
    dueDate: values.dueDate || null,
    placeOfSupply: values.placeOfSupply || null,
    notes: orNull(values.notes),
    lines: values.lines.map((line) => ({
      itemId: line.itemId ? Number(line.itemId) : null,
      name: orNull(line.name),
      description: orNull(line.description),
      hsnSacCode: orNull(line.hsnSacCode),
      unit: orNull(line.unit),
      quantity: line.quantity.trim(),
      unitPrice: orNull(line.unitPrice),
      gstRate: line.gstRate || null,
    })),
  }
}
