import { formatMonth } from '../../utils/dates'
import { formatRupees } from '../../utils/money'

function show(value, kind) {
  if (value === null || value === undefined) return ''
  if (kind === 'money') return formatRupees(value)
  if (kind === 'month') return formatMonth(value)
  if (kind === 'number') return value.toLocaleString('en-IN')
  return value
}

/** Draws a report's { columns, rows, totals }. Numbers line up on the right. */
export default function ReportTable({ table }) {
  const align = (kind) => (kind === 'text' || kind === 'month' ? 'text-left' : 'text-right tabular-nums')
  return (
    <div className="mt-4 overflow-x-auto rounded-lg border border-slate-200 bg-white">
      <table className="min-w-full text-sm">
        <thead className="bg-slate-50 text-slate-600">
          <tr>
            {table.columns.map((column) => (
              <th key={column.label} scope="col" className={`px-4 py-2 font-medium ${align(column.kind)}`}>
                {column.label}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-100">
          {table.rows.length === 0 && (
            <tr>
              <td colSpan={table.columns.length} className="px-4 py-6 text-center text-slate-500">
                Nothing in this period.
              </td>
            </tr>
          )}
          {table.rows.map((row, index) => (
            <tr key={index}>
              {row.map((value, i) => (
                <td key={i} className={`whitespace-nowrap px-4 py-2 ${align(table.columns[i].kind)}`}>
                  {show(value, table.columns[i].kind)}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
        <tfoot className="border-t-2 border-slate-200 font-semibold">
          {table.totals.map((row, index) => (
            <tr key={index}>
              {row.map((value, i) => (
                <td key={i} className={`whitespace-nowrap px-4 py-2 ${i === 0 ? 'text-left' : align(table.columns[i].kind)}`}>
                  {i === 0 ? value : show(value, table.columns[i].kind)}
                </td>
              ))}
            </tr>
          ))}
        </tfoot>
      </table>
    </div>
  )
}
