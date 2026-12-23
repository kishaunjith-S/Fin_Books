import { useEffect, useMemo, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router'
import { errorMessage } from '../../api/errors'
import { getAccountLedger } from '../../api/ledger'
import Alert from '../../components/Alert'
import { sourceLink } from '../../constants/accountTypes'
import { formatDate } from '../../utils/dates'
import { formatRupees } from '../../utils/money'
import { presetPeriods } from '../../utils/periods'

/** /accounts/:id?from=&to= — one account's lines in a period, with the balance after each. */
export default function AccountLedgerPage() {
  const { id } = useParams()
  const [searchParams, setSearchParams] = useSearchParams()
  const presets = useMemo(() => presetPeriods(), [])
  const thisYear = presets.find((p) => p.key === 'this-fy')
  const from = searchParams.get('from') ?? thisYear.from
  const to = searchParams.get('to') ?? thisYear.to

  const requestKey = `${id}|${from}|${to}`
  const [result, setResult] = useState({ key: null, data: null, error: null })

  useEffect(() => {
    let cancelled = false
    getAccountLedger(id, { from, to })
      .then((data) => !cancelled && setResult({ key: requestKey, data, error: null }))
      .catch((err) => !cancelled && setResult({ key: requestKey, data: null, error: errorMessage(err) }))
    return () => { cancelled = true }
  }, [id, from, to, requestKey])

  const loading = result.key !== requestKey
  const data = loading ? null : result.data
  const presetKey = presets.find((p) => p.from === from && p.to === to)?.key ?? 'custom'

  function choose(changes) {
    const next = new URLSearchParams(searchParams)
    Object.entries(changes).forEach(([name, value]) => next.set(name, value))
    setSearchParams(next)
  }

  return (
    <div>
      <Link to="/accounts" className="text-sm text-blue-700 hover:underline">← Chart of accounts</Link>
      <h1 className="mt-2 text-2xl font-semibold">
        {data ? `${data.account.code} ${data.account.name}` : 'Account'}
      </h1>

      <div className="mt-4 flex flex-wrap items-end gap-3 text-sm">
        <label className="flex flex-col gap-1">
          <span className="text-slate-600">Period</span>
          <select value={presetKey} className="rounded-md border border-slate-300 px-2 py-1.5"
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
          <input type="date" value={from} max={to} className="rounded-md border border-slate-300 px-2 py-1"
            onChange={(event) => event.target.value && choose({ from: event.target.value })} />
        </label>
        <label className="flex flex-col gap-1">
          <span className="text-slate-600">To</span>
          <input type="date" value={to} min={from} className="rounded-md border border-slate-300 px-2 py-1"
            onChange={(event) => event.target.value && choose({ to: event.target.value })} />
        </label>
      </div>

      {loading && <p className="mt-4 text-sm text-slate-500">Loading…</p>}
      {!loading && <Alert>{result.error}</Alert>}

      {data && (
        <div className="mt-4 overflow-x-auto rounded-lg border border-slate-200 bg-white">
          <table className="min-w-full text-sm">
            <thead className="bg-slate-50 text-slate-600">
              <tr>
                <th scope="col" className="px-4 py-2 text-left font-medium">Date</th>
                <th scope="col" className="px-4 py-2 text-left font-medium">Description</th>
                <th scope="col" className="px-4 py-2 text-right font-medium">Debit</th>
                <th scope="col" className="px-4 py-2 text-right font-medium">Credit</th>
                <th scope="col" className="px-4 py-2 text-right font-medium">Balance</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              <tr className="text-slate-600">
                <td className="whitespace-nowrap px-4 py-2">{formatDate(data.from)}</td>
                <td className="px-4 py-2" colSpan={3}>Opening balance</td>
                <td className="whitespace-nowrap px-4 py-2 text-right tabular-nums">{formatRupees(data.openingBalance)}</td>
              </tr>
              {data.lines.map((line, index) => {
                const link = sourceLink(line)
                return (
                  <tr key={`${line.entryId}-${index}`}>
                    <td className="whitespace-nowrap px-4 py-2">{formatDate(line.date)}</td>
                    <td className="px-4 py-2">
                      {link ? <Link to={link} className="text-blue-700 hover:underline">{line.description}</Link>
                        : line.description}
                      {line.reversed && <span className="ml-2 text-xs text-slate-400">reversed</span>}
                    </td>
                    <td className="whitespace-nowrap px-4 py-2 text-right tabular-nums">
                      {Number(line.debit) > 0 && formatRupees(line.debit)}
                    </td>
                    <td className="whitespace-nowrap px-4 py-2 text-right tabular-nums">
                      {Number(line.credit) > 0 && formatRupees(line.credit)}
                    </td>
                    <td className="whitespace-nowrap px-4 py-2 text-right tabular-nums">{formatRupees(line.balance)}</td>
                  </tr>
                )
              })}
            </tbody>
            <tfoot className="border-t-2 border-slate-200 font-semibold">
              <tr>
                <td className="whitespace-nowrap px-4 py-2">{formatDate(data.to)}</td>
                <td className="px-4 py-2" colSpan={3}>Closing balance</td>
                <td className="whitespace-nowrap px-4 py-2 text-right tabular-nums">{formatRupees(data.closingBalance)}</td>
              </tr>
            </tfoot>
          </table>
          {data.lines.length === 0 && <p className="px-4 py-4 text-sm text-slate-500">No entries in this period.</p>}
        </div>
      )}
    </div>
  )
}
