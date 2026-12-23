import { describe, expect, it } from 'vitest'
import { EMPTY_ITEM, toItemRequest, validateItem } from './itemForm'

const valid = { ...EMPTY_ITEM, name: 'Ball Pen', sellingPrice: '12.50', hsnSacCode: '9608' }

describe('validateItem', () => {
  it('accepts a valid item', () => {
    expect(validateItem(valid)).toEqual({})
  })

  it('needs a name and a price', () => {
    const errors = validateItem({ ...valid, name: '  ', sellingPrice: '' })
    expect(errors.name).toBe('must not be blank')
    expect(errors.sellingPrice).toMatch(/at most 2 decimals/)
  })

  it.each(['-1', '12.505', '1e3', '12,50'])('rejects the price %s', (price) => {
    expect(validateItem({ ...valid, sellingPrice: price }).sellingPrice).toBeDefined()
  })

  it.each(['0', '12.5', '1250.00'])('accepts the price %s', (price) => {
    expect(validateItem({ ...valid, sellingPrice: price })).toEqual({})
  })

  it('checks the code length', () => {
    expect(validateItem({ ...valid, hsnSacCode: '96081' }).hsnSacCode).toBe('must be 4, 6 or 8 digits')
  })

  it('matches the code to the item type', () => {
    expect(validateItem({ ...valid, itemType: 'SERVICE', hsnSacCode: '9608' }).hsnSacCode).toMatch(/starts with 99/)
    expect(validateItem({ ...valid, itemType: 'GOODS', hsnSacCode: '998311' }).hsnSacCode).toMatch(/SAC codes/)
    expect(validateItem({ ...valid, itemType: 'SERVICE', hsnSacCode: '998311' })).toEqual({})
  })
})

describe('toItemRequest', () => {
  it('keeps the price as exact text', () => {
    expect(toItemRequest({ ...valid, sellingPrice: ' 0.10 ' }).sellingPrice).toBe('0.10')
  })
})
