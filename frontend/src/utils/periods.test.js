import { describe, expect, it } from 'vitest'
import { financialYearStart, presetPeriods } from './periods'

describe('financial year', () => {
  it('starts on 1 April: March belongs to the year before', () => {
    expect(financialYearStart('2027-03-31')).toBe('2026-04-01')
    expect(financialYearStart('2027-04-01')).toBe('2027-04-01')
  })
})

describe('preset periods', () => {
  const byKey = (today) => Object.fromEntries(presetPeriods(today).map((p) => [p.key, p]))

  it('works out each period from today', () => {
    const periods = byKey('2027-01-15')
    expect(periods['this-month']).toMatchObject({ from: '2027-01-01', to: '2027-01-31' })
    expect(periods['last-month']).toMatchObject({ from: '2026-12-01', to: '2026-12-31' })
    expect(periods['this-fy']).toMatchObject({ from: '2026-04-01', to: '2027-03-31', label: 'This financial year (FY 2026-27)' })
    expect(periods['last-fy']).toMatchObject({ from: '2025-04-01', to: '2026-03-31' })
  })

  it('handles February in a leap year and a January "last month"', () => {
    expect(byKey('2028-02-10')['this-month'].to).toBe('2028-02-29')
    expect(byKey('2027-01-05')['last-month'].from).toBe('2026-12-01')
    expect(byKey('2027-12-31')['this-month'].to).toBe('2027-12-31')
  })
})
