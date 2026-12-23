import { createItem, deleteItem, getItem, setItemActive, updateItem } from '../../api/items'

// Field names match the backend's ItemRequest.
export const EMPTY_ITEM = {
  itemType: 'GOODS',
  name: '',
  sku: '',
  description: '',
  unit: '',
  hsnSacCode: '',
  sellingPrice: '',
  gstRate: '18',
}

const PATTERNS = {
  hsnSac: /^[0-9]{4}([0-9]{2}){0,2}$/,
  // Up to 13 digits before the point and 2 after: NUMERIC(15,2).
  money: /^[0-9]{1,13}(\.[0-9]{1,2})?$/,
}

/** Quick browser checks; the backend checks everything again. */
export function validateItem(values) {
  const errors = {}
  const text = (key) => (values[key] ?? '').trim()

  if (!text('name')) errors.name = 'must not be blank'

  const code = text('hsnSacCode')
  if (code && !PATTERNS.hsnSac.test(code)) {
    errors.hsnSacCode = 'must be 4, 6 or 8 digits'
  } else if (code && values.itemType === 'SERVICE' && !code.startsWith('99')) {
    errors.hsnSacCode = 'a service needs a SAC code, which starts with 99'
  } else if (code && values.itemType === 'GOODS' && code.startsWith('99')) {
    errors.hsnSacCode = 'codes starting with 99 are SAC codes for services'
  }

  if (!PATTERNS.money.test(text('sellingPrice'))) {
    errors.sellingPrice = 'must be an amount of 0 or more, with at most 2 decimals'
  }
  if (!values.gstRate) errors.gstRate = 'must not be blank'
  return errors
}

/**
 * Form values -> request body. The price stays a string ("12.50"): JSON numbers become
 * JavaScript floating-point numbers, while the backend reads this text straight into an
 * exact BigDecimal.
 */
export function toItemRequest(values) {
  return { ...values, sellingPrice: values.sellingPrice.trim() }
}

export const itemApi = {
  get: getItem,
  create: createItem,
  update: updateItem,
  setActive: setItemActive,
  remove: deleteItem,
}
