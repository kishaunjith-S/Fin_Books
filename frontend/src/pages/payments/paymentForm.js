import { todayIso } from '../../utils/dates'

// Money is added and compared here, so it is held as whole paise (integers): in JavaScript,
// 0.1 + 0.2 is 0.30000000000000004, but 10 + 20 is exactly 30.

const MONEY = /^[0-9]{1,13}(\.[0-9]{1,2})?$/

/** "12.5" -> 1250 paise. Only for text that matches MONEY. */
export function toPaise(text) {
  const [rupees, paise = ''] = text.trim().split('.')
  return Number(rupees) * 100 + Number(paise.padEnd(2, '0'))
}

/** 1250 -> "12.50". */
export function fromPaise(paise) {
  return `${Math.floor(paise / 100)}.${String(paise % 100).padStart(2, '0')}`
}

/** A JSON number from the backend (1475 or 12.5) -> paise, without float surprises. */
export function amountToPaise(amount) {
  return Math.round(Number(amount) * 100)
}

export function newPayment() {
  return {
    customerId: '',
    paymentDate: todayIso(),
    amount: '',
    mode: 'BANK_TRANSFER',
    reference: '',
    notes: '',
    // invoiceId -> share typed for it (text), e.g. { 12: '1000.00' }
    shares: {},
  }
}

const isMoney = (text) => MONEY.test(text.trim())

/** Paise of every valid share typed so far. */
export function allocatedPaise(shares) {
  return Object.values(shares)
    .filter((text) => text.trim() !== '' && isMoney(text))
    .reduce((sum, text) => sum + toPaise(text), 0)
}

/**
 * Fills the shares from the oldest invoice on, each up to its balance, until the amount
 * is used up. `invoices` must be sorted oldest first.
 */
export function applyOldestFirst(amountText, invoices) {
  let left = isMoney(amountText) ? toPaise(amountText) : 0
  const shares = {}
  for (const invoice of invoices) {
    if (left === 0) break
    const share = Math.min(left, amountToPaise(invoice.balanceDue))
    if (share > 0) {
      shares[invoice.id] = fromPaise(share)
      left -= share
    }
  }
  return shares
}

/**
 * values -> { field: message }. Share errors are keyed "shares.<invoiceId>".
 * `invoices` are the customer's unpaid invoices (for their balances).
 */
export function validatePayment(values, invoices) {
  const errors = {}
  if (!values.customerId) errors.customerId = 'choose a customer'
  if (!values.paymentDate) errors.paymentDate = 'is required'
  else if (values.paymentDate > todayIso()) errors.paymentDate = 'cannot be in the future'

  const amount = values.amount.trim()
  if (!amount) errors.amount = 'is required'
  else if (!isMoney(amount) || toPaise(amount) === 0) errors.amount = 'must be an amount like 1250 or 1250.50'

  if (values.reference.length > 50) errors.reference = 'must be at most 50 characters'
  if (values.notes.length > 500) errors.notes = 'must be at most 500 characters'

  let shareCount = 0
  for (const invoice of invoices) {
    const text = (values.shares[invoice.id] ?? '').trim()
    if (!text) continue
    if (!isMoney(text)) {
      errors[`shares.${invoice.id}`] = 'must be an amount'
    } else if (toPaise(text) > amountToPaise(invoice.balanceDue)) {
      errors[`shares.${invoice.id}`] = 'is more than the balance due'
    } else if (toPaise(text) > 0) {
      shareCount++
    }
  }

  if (values.customerId && shareCount === 0) {
    errors.shares = 'apply the payment to at least one invoice'
  } else if (!errors.amount && shareCount > 0 && allocatedPaise(values.shares) !== toPaise(amount)) {
    errors.shares = 'the amounts applied must add up to the payment amount'
  }
  return errors
}

/** Form values -> PaymentRequest. Money stays text, so it reaches BigDecimal exactly. */
export function toPaymentRequest(values) {
  const orNull = (text) => (text.trim() === '' ? null : text.trim())
  return {
    customerId: Number(values.customerId),
    paymentDate: values.paymentDate,
    amount: values.amount.trim(),
    mode: values.mode,
    reference: orNull(values.reference),
    notes: orNull(values.notes),
    allocations: Object.entries(values.shares)
      .filter(([, text]) => text.trim() !== '' && toPaise(text) > 0)
      .map(([invoiceId, text]) => ({ invoiceId: Number(invoiceId), amount: text.trim() })),
  }
}
