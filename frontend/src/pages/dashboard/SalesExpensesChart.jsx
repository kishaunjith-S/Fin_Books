import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { formatRupees } from '../../utils/money'
import { chartRows } from './chartRows'

// Slots 1 and 2 of the charting palette (blue, orange): checked as a pair for colour-blind
// readers. A legend, the tooltip and the table view below mean no figure is told by colour alone.
const SALES = '#257de0'
const EXPENSES = '#f47230'

const compact = new Intl.NumberFormat('en-IN', { notation: 'compact', maximumFractionDigits: 1 })

export default function SalesExpensesChart({ months }) {
  const rows = chartRows(months)
  return (
    <figure>
      <div className="h-72">
        <ResponsiveContainer width="100%" height="100%">
          <BarChart data={rows} barGap={2} margin={{ top: 8, right: 8, bottom: 0, left: 8 }}>
            <CartesianGrid vertical={false} stroke="#e2e8f0" />
            <XAxis dataKey="label" tickLine={false} axisLine={{ stroke: '#cbd5e1' }}
              tick={{ fontSize: 12, fill: '#64748b' }} />
            <YAxis tickFormatter={(v) => `₹${compact.format(v)}`} tickLine={false} axisLine={false}
              tick={{ fontSize: 12, fill: '#64748b' }} width={56} />
            <Tooltip formatter={(value) => formatRupees(value)} cursor={{ fill: '#f1f5f9' }}
              itemSorter={(item) => (item.dataKey === 'sales' ? 0 : 1)} itemStyle={{ color: '#334155' }} />
            {/* Legend text in the normal text colour (the square carries the series colour), in drawing order. */}
            <Legend iconType="square" itemSorter={null} wrapperStyle={{ fontSize: 13 }}
              formatter={(name) => <span style={{ color: '#334155' }}>{name}</span>} />
            <Bar dataKey="sales" name="Sales (before GST)" fill={SALES} radius={[4, 4, 0, 0]} maxBarSize={18} />
            <Bar dataKey="expenses" name="Expenses (before GST)" fill={EXPENSES} radius={[4, 4, 0, 0]} maxBarSize={18} />
          </BarChart>
        </ResponsiveContainer>
      </div>
      <details className="mt-2 text-sm">
        <summary className="cursor-pointer text-slate-600">Show as a table</summary>
        <table className="mt-2 min-w-full">
          <thead className="text-slate-600">
            <tr><th className="py-1 text-left font-medium">Month</th>
              <th className="py-1 text-right font-medium">Sales</th>
              <th className="py-1 text-right font-medium">Expenses</th></tr>
          </thead>
          <tbody>
            {rows.map((r) => (
              <tr key={r.label}><td className="py-1">{r.label}</td>
                <td className="py-1 text-right tabular-nums">{formatRupees(r.sales)}</td>
                <td className="py-1 text-right tabular-nums">{formatRupees(r.expenses)}</td></tr>
            ))}
          </tbody>
        </table>
      </details>
    </figure>
  )
}
