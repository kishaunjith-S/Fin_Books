import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { formatRupees } from '../../utils/money'
import { chartRows } from './chartRows'

// Slots 1 and 2 of the charting palette (blue, orange), checked as a pair for colour-blind
// readers, with their own steps for dark mode: the colours are CSS variables (index.css, --chart-*).
// A legend, the tooltip and the table view below mean no figure is told by colour alone.
const SALES = 'var(--chart-sales)'
const EXPENSES = 'var(--chart-expenses)'

const compact = new Intl.NumberFormat('en-IN', { notation: 'compact', maximumFractionDigits: 1 })

export default function SalesExpensesChart({ months }) {
  const rows = chartRows(months)
  return (
    <figure>
      <div className="h-72">
        <ResponsiveContainer width="100%" height="100%">
          <BarChart data={rows} barGap={2} margin={{ top: 8, right: 8, bottom: 0, left: 8 }}>
            <CartesianGrid vertical={false} stroke="var(--chart-grid)" />
            <XAxis dataKey="label" tickLine={false} axisLine={{ stroke: 'var(--chart-axis)' }}
              tick={{ fontSize: 12, fill: 'var(--chart-tick)' }} />
            <YAxis tickFormatter={(v) => `₹${compact.format(v)}`} tickLine={false} axisLine={false}
              tick={{ fontSize: 12, fill: 'var(--chart-tick)' }} width={56} />
            <Tooltip formatter={(value) => formatRupees(value)} cursor={{ fill: 'var(--chart-cursor)' }}
              itemSorter={(item) => (item.dataKey === 'sales' ? 0 : 1)} itemStyle={{ color: 'var(--chart-text)' }}
              contentStyle={{ background: 'var(--surface)', border: '1px solid var(--color-slate-200)', borderRadius: 10, boxShadow: '0 8px 24px -8px rgb(0 0 0 / .25)' }}
              labelStyle={{ color: 'var(--chart-text)', fontWeight: 600 }} />
            {/* Legend text in the normal text colour (the square carries the series colour), in drawing order. */}
            <Legend iconType="square" itemSorter={null} wrapperStyle={{ fontSize: 13 }}
              formatter={(name) => <span style={{ color: 'var(--chart-text)' }}>{name}</span>} />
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
