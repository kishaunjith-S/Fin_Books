import { formatMonth } from '../../utils/dates'

/** The dashboard's months as chart rows: { label: "Jan 2027", sales: 1015, expenses: 400 }. */
export function chartRows(months) {
  return months.map((m) => ({ label: formatMonth(m.month), sales: Number(m.sales), expenses: Number(m.expenses) }))
}
