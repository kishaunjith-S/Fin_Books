import { addDays, todayIso } from './dates'

// Report periods. India's financial year runs from 1 April to 31 March, so in January 2027
// "this financial year" is 1 Apr 2026 - 31 Mar 2027 (called FY 2026-27).

/** The 1 April on or before `isoDate`. */
export function financialYearStart(isoDate) {
  const [year, month] = isoDate.split('-').map(Number)
  return `${month >= 4 ? year : year - 1}-04-01`
}

function firstOfMonth(isoDate) {
  return `${isoDate.slice(0, 8)}01`
}

function lastOfMonth(isoDate) {
  const [year, month] = isoDate.split('-').map(Number)
  const next = month === 12 ? `${year + 1}-01-01` : `${year}-${String(month + 1).padStart(2, '0')}-01`
  return addDays(next, -1)
}

/** The choices of the period picker, worked out from `today` ("2027-01-15"). */
export function presetPeriods(today = todayIso()) {
  const fyStart = financialYearStart(today)
  const fyYear = Number(fyStart.slice(0, 4))
  const lastMonthEnd = addDays(firstOfMonth(today), -1)
  return [
    { key: 'this-month', label: 'This month', from: firstOfMonth(today), to: lastOfMonth(today) },
    { key: 'last-month', label: 'Last month', from: firstOfMonth(lastMonthEnd), to: lastMonthEnd },
    { key: 'this-fy', label: `This financial year (FY ${fyYear}-${String(fyYear + 1).slice(2)})`,
      from: fyStart, to: `${fyYear + 1}-03-31` },
    { key: 'last-fy', label: `Last financial year (FY ${fyYear - 1}-${String(fyYear).slice(2)})`,
      from: `${fyYear - 1}-04-01`, to: `${fyYear}-03-31` },
  ]
}
