import { useEffect, useMemo, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { getReport } from '../../api/reports'
import { errorMessage } from '../../api/errors'
import Alert from '../../components/Alert'
import { csvBlob } from '../../utils/csv'
import { formatDate, todayIso } from '../../utils/dates'
import { presetPeriods } from '../../utils/periods'
import { saveFile } from '../../utils/saveFile'
import { REPORTS, findReport } from './reportDefinitions'
import ReportTable from './ReportTable'
import { TableSkeleton } from '../../components/Skeleton'

/**
 * /reports?report=gst-summary&from=2026-04-01&to=2027-03-31
 * The chosen report and period live in the URL, so a report can be bookmarked or shared
 * with a colleague, and Back returns to the previous one.
 */
export default function ReportsPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const presets = useMemo(() => presetPeriods(), [])
  const report = findReport(searchParams.get('report'))
  const thisYear = presets.find((p) => p.key === 'this-fy')
  const from = searchParams.get('from') ?? thisYear.from
  const to = searchParams.get('to') ?? thisYear.to
  const asOf = searchParams.get('asOf') ?? todayIso()

  const [result, setResult] = useState({ key: null, data: null, error: null })
  const requestKey = `${report.key}|${report.dates === 'period' ? `${from}|${to}` : report.dates === 'asOf' ? asOf : ''}`

  useEffect(() => {
    let cancelled = false
    const params = { period: { from, to }, asOf: { asOf }, today: undefined }[report.dates]
    getReport(report.key, params)
      .then((data) => !cancelled && setResult({ key: requestKey, data, error: null }))
      .catch((err) => !cancelled && setResult({ key: requestKey, data: null, error: errorMessage(err) }))
    return () => { cancelled = true }
  }, [report.key, report.dates, from, to, asOf, requestKey])

  const loading = result.key !== requestKey
  const table = !loading && result.data ? report.table(result.data) : null

  function choose(changes) {
    const next = new URLSearchParams(searchParams)
    Object.entries(changes).forEach(([name, value]) => next.set(name, value))
    setSearchParams(next)
  }

  function exportCsv() {
    const header = table.columns.map((column) => column.label)
    const name = report.dates === 'period' ? `${report.key}_${from}_${to}.csv` : `${report.key}_${result.data.asOf}.csv`
    saveFile(csvBlob([header, ...table.rows, ...table.totals]), name)
  }

  const presetKey = presets.find((p) => p.from === from && p.to === to)?.key ?? 'custom'

  return (
    <div>
      <h1 className="text-2xl font-semibold tracking-tight text-slate-900">Reports</h1>

      <nav aria-label="Reports" className="mt-4 flex flex-wrap gap-2">
        {REPORTS.map((r) => (
          <Link key={r.key} to={`?${new URLSearchParams({ ...Object.fromEntries(searchParams), report: r.key })}`}
            aria-current={r.key === report.key ? 'page' : undefined}
            className={`rounded-full px-3.5 py-1.5 text-sm font-medium transition duration-150 ${r.key === report.key
              ? 'bg-brand-600 text-white shadow-sm' : 'bg-surface text-slate-700 ring-1 ring-slate-200 hover:bg-slate-50 hover:ring-slate-300'}`}>
            {r.title}
          </Link>
        ))}
      </nav>

      <section className="mt-6">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div>
            <h2 className="text-lg font-medium">{report.title}</h2>
            <p className="mt-1 max-w-2xl text-sm text-slate-500">{report.description}</p>
          </div>
          <button type="button" onClick={exportCsv} disabled={!table}
            className="rounded-md bg-surface px-3 py-2 text-sm font-medium ring-1 ring-slate-300 hover:bg-slate-50 disabled:opacity-50">
            Export CSV
          </button>
        </div>

        {report.dates === 'asOf' && (
          <label className="mt-4 flex w-fit flex-col gap-1 text-sm">
            <span className="text-slate-600">As of</span>
            <input type="date" value={asOf} className="input w-auto px-2 py-1"
              onChange={(event) => event.target.value && choose({ asOf: event.target.value })} />
          </label>
        )}
        {report.dates === 'period' && (
          <div className="mt-4 flex flex-wrap items-end gap-3 text-sm">
            <label className="flex flex-col gap-1">
              <span className="text-slate-600">Period</span>
              <select value={presetKey} className="input w-auto px-2 py-1.5"
                onChange={(event) => {
                  const preset = presets.find((p) => p.key === event.target.value)
                  if (preset) choose({ from: preset.from, to: preset.to })
                }}>
                {presets.map((p) => <option key={p.key} value={p.key}>{p.label}</option>)}
                <option value="custom" disabled>Custom dates</option>
              </select>
            </label>
            <label className="flex flex-col gap-1">
              <span className="text-slate-600">From</span>
              <input type="date" value={from} max={to} className="input w-auto px-2 py-1"
                onChange={(event) => event.target.value && choose({ from: event.target.value })} />
            </label>
            <label className="flex flex-col gap-1">
              <span className="text-slate-600">To</span>
              <input type="date" value={to} min={from} className="input w-auto px-2 py-1"
                onChange={(event) => event.target.value && choose({ to: event.target.value })} />
            </label>
          </div>
        )}
        {report.dates === 'today' && result.data && (
          <p className="mt-4 text-sm text-slate-600">As of today, {formatDate(result.data.asOf)}.</p>
        )}

        {loading && <TableSkeleton rows={8} />}
        {!loading && <Alert>{result.error}</Alert>}
        {table && <ReportTable table={table} />}
      </section>
    </div>
  )
}
