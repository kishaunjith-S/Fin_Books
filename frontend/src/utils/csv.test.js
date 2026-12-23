import { describe, expect, it } from 'vitest'
import { toCsv } from './csv'

describe('toCsv', () => {
  it('quotes cells with commas, quotes or line breaks', () => {
    expect(toCsv([['Name', 'Sales'], ['Sharma "& Sons", Pune', 1500.5], ['Two\nlines', 0]]))
      .toBe('Name,Sales\r\n"Sharma ""& Sons"", Pune",1500.5\r\n"Two\nlines",0')
  })

  it('stops text being read as a spreadsheet formula, but leaves negative numbers alone', () => {
    expect(toCsv([['=HYPERLINK("x")', '-cash', -250]])).toBe(`"'=HYPERLINK(""x"")",'-cash,-250`)
  })

  it('writes empty cells for missing values', () => {
    expect(toCsv([[null, undefined, 'a']])).toBe(',,a')
  })
})
