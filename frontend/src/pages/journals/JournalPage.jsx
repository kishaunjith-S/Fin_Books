import { useEffect, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router'
import { usePermissions } from '../../auth/authContext'
import { errorMessage } from '../../api/errors'
import { getJournal, reverseJournal } from '../../api/ledger'
import Alert from '../../components/Alert'
import { sourceLink } from '../../constants/accountTypes'
import { formatDate } from '../../utils/dates'
import { formatRupees } from '../../utils/money'
import { ENTRY_KIND_LABELS } from './journalKinds'

/** /journals/:id: one journal entry (manual or not) with its lines; a manual one can be reversed. */
export default function JournalPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const { canEdit } = usePermissions()
  const flashMessage = useLocation().state?.message
  const [result, setResult] = useState({ id: null, journal: null, error: null })
  const [actionError, setActionError] = useState(null)
  const [reversing, setReversing] = useState(false)

  useEffect(() => {
    let ignore = false
    getJournal(id)
      .then((journal) => !ignore && setResult({ id, journal, error: null }))
      .catch((err) => !ignore && setResult({ id, journal: null, error: errorMessage(err) }))
    return () => { ignore = true }
  }, [id])

  async function handleReverse() {
    if (!window.confirm('Post a reversing entry on the same date? The journal and its reversal will cancel out.')) return
    setReversing(true)
    setActionError(null)
    try {
      const reversal = await reverseJournal(id)
      navigate(`/journals/${reversal.id}`, { state: { message: 'Reversed. This is the reversing entry.' } })
    } catch (err) {
      setActionError(errorMessage(err))
    } finally {
      setReversing(false)
    }
  }

  const { journal, error } = result
  if (error) return <div><Alert>{error}</Alert><BackLink /></div>
  if (result.id !== id || !journal) return <p className="text-sm text-slate-500">Loading…</p>

  const record = journal.sourceId && sourceLink({ kind: journal.kind, sourceId: journal.sourceId,
    reversed: Boolean(journal.reversedByEntryId), entryId: journal.id })
  return (
    <div className="max-w-3xl">
      <BackLink />
      <div className="mt-2 flex flex-wrap items-center gap-3">
        <h1 className="text-2xl font-semibold">{journal.description}</h1>
        <span className="rounded-full bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-600">
          {ENTRY_KIND_LABELS[journal.kind]}
        </span>
      </div>
      <p className="mt-1 text-sm text-slate-500">
        Entry {journal.id}, dated {formatDate(journal.date)}.
        {record && <> <Link to={record} className="text-brand-600 hover:underline">Open the record</Link>.</>}
      </p>
      {journal.reversesEntryId && (
        <p className="mt-2 text-sm">
          Reverses <Link to={`/journals/${journal.reversesEntryId}`} className="text-brand-600 hover:underline">
            entry {journal.reversesEntryId}</Link>.
        </p>
      )}
      {journal.reversedByEntryId && (
        <p className="mt-2 text-sm">
          Reversed by <Link to={`/journals/${journal.reversedByEntryId}`} className="text-brand-600 hover:underline">
            entry {journal.reversedByEntryId}</Link>.
        </p>
      )}
      <Alert kind="success">{flashMessage}</Alert>
      <Alert>{actionError}</Alert>

      <div className="mt-4 overflow-hidden rounded-lg border border-slate-200 bg-white">
        <table className="min-w-full text-sm">
          <thead className="bg-slate-50 text-slate-600">
            <tr>
              <th scope="col" className="px-4 py-2 text-left font-medium">Account</th>
              <th scope="col" className="px-4 py-2 text-right font-medium">Debit</th>
              <th scope="col" className="px-4 py-2 text-right font-medium">Credit</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {journal.lines.map((line, index) => (
              <tr key={index}>
                <td className="px-4 py-2">
                  <Link to={`/accounts/${line.accountId}`} className="text-blue-700 hover:underline">
                    {line.accountCode} {line.accountName}
                  </Link>
                </td>
                <td className="px-4 py-2 text-right tabular-nums">{Number(line.debit) ? formatRupees(line.debit) : ''}</td>
                <td className="px-4 py-2 text-right tabular-nums">{Number(line.credit) ? formatRupees(line.credit) : ''}</td>
              </tr>
            ))}
          </tbody>
          <tfoot className="border-t-2 border-slate-200 font-semibold">
            <tr>
              <td className="px-4 py-2">Total</td>
              <td className="px-4 py-2 text-right tabular-nums">{formatRupees(journal.totalDebit)}</td>
              <td className="px-4 py-2 text-right tabular-nums">{formatRupees(journal.totalCredit)}</td>
            </tr>
          </tfoot>
        </table>
      </div>

      {canEdit && journal.kind === 'MANUAL' && !journal.reversedByEntryId && (
        <button type="button" onClick={handleReverse} disabled={reversing}
          className="mt-4 rounded-md border border-red-200 bg-white px-3 py-2 text-sm text-red-700 hover:bg-red-50 disabled:opacity-50">
          {reversing ? 'Reversing…' : 'Reverse this journal'}
        </button>
      )}
    </div>
  )
}

function BackLink() {
  return <Link to="/journals" className="text-sm text-brand-600 hover:underline">← Manual journals</Link>
}
