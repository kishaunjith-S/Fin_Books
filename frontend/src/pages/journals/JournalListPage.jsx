import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { errorMessage } from '../../api/errors'
import { listJournals } from '../../api/ledger'
import Alert from '../../components/Alert'
import ListPageHeader from '../../components/list/ListPageHeader'
import Pagination from '../../components/list/Pagination'
import { formatDate } from '../../utils/dates'
import { formatRupees } from '../../utils/money'
import { ENTRY_KIND_LABELS } from './journalKinds'

/** /journals: manual journals and their reversals, newest first. */
export default function JournalListPage() {
  const [page, setPage] = useState(0)
  const [result, setResult] = useState({ page: null, data: null, error: null })

  useEffect(() => {
    let ignore = false
    listJournals({ page })
      .then((data) => !ignore && setResult({ page, data, error: null }))
      .catch((err) => !ignore && setResult({ page, data: null, error: errorMessage(err) }))
    return () => { ignore = true }
  }, [page])

  const { data, error } = result
  return (
    <div>
      <ListPageHeader title="Manual journals" newPath="/journals/new" newLabel="New journal" />
      <p className="mt-1 max-w-3xl text-sm text-slate-500">
        For what no invoice, payment or expense records: opening balances, money the owner puts in, a loan,
        GST paid to the government. A journal is never edited; a wrong one is reversed.
      </p>
      <Alert>{error}</Alert>

      <div className="mt-4 overflow-hidden rounded-lg border border-slate-200 bg-white">
        <table className="min-w-full text-sm">
          <thead className="bg-slate-50 text-slate-600">
            <tr>
              <th scope="col" className="px-4 py-2 text-left font-medium">Date</th>
              <th scope="col" className="px-4 py-2 text-left font-medium">Description</th>
              <th scope="col" className="px-4 py-2 text-right font-medium">Amount</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {result.page !== page && <tr><td colSpan={3} className="px-4 py-3 text-slate-500">Loading…</td></tr>}
            {data?.content.length === 0 && (
              <tr><td colSpan={3} className="px-4 py-6 text-center text-slate-500">No manual journals yet.</td></tr>
            )}
            {result.page === page && data?.content.map((journal) => (
              <tr key={journal.id}>
                <td className="whitespace-nowrap px-4 py-2">{formatDate(journal.date)}</td>
                <td className="px-4 py-2">
                  <Link to={`/journals/${journal.id}`} className="text-blue-700 hover:underline">
                    {journal.description}
                  </Link>
                  {journal.kind === 'MANUAL_REVERSED' && (
                    <span className="ml-2 text-xs text-slate-400">{ENTRY_KIND_LABELS.MANUAL_REVERSED}</span>
                  )}
                  {journal.reversedByEntryId && <span className="ml-2 text-xs text-slate-400">reversed</span>}
                </td>
                <td className="whitespace-nowrap px-4 py-2 text-right tabular-nums">{formatRupees(journal.total)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <Pagination data={data} onPageChange={setPage} />
    </div>
  )
}
