import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { usePermissions } from '../../auth/authContext'
import { errorMessage } from '../../api/errors'
import { createJournal, listAccounts } from '../../api/ledger'
import Alert from '../../components/Alert'
import FormField, { inputClass } from '../../components/form/FormField'
import { ACCOUNT_TYPES } from '../../constants/accountTypes'
import { todayIso } from '../../utils/dates'
import { formatRupees } from '../../utils/money'
import { toPaise } from './journalKinds'

const emptyLine = () => ({ accountId: '', debit: '', credit: '' })
const amountClass = `${inputClass} text-right tabular-nums`

/**
 * /journals/new: a manual journal. Each line takes a debit or a credit; the totals and the
 * difference are shown as you type, and Save stays off until the two sides are equal.
 * The server checks everything again.
 */
export default function JournalFormPage() {
  const navigate = useNavigate()
  const { canEdit } = usePermissions()
  const [accounts, setAccounts] = useState(null)
  const [date, setDate] = useState(todayIso())
  const [description, setDescription] = useState('')
  const [lines, setLines] = useState([emptyLine(), emptyLine()])
  const [error, setError] = useState(null)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    listAccounts()
      // Inactive accounts and Accounts receivable (kept by invoices and payments) are not offered.
      .then((data) => setAccounts(data.accounts.filter((a) => a.active && a.systemKey !== 'RECEIVABLE')))
      .catch((err) => setError(errorMessage(err)))
  }, [])

  function change(index, field, value) {
    setLines((previous) => previous.map((line, i) => {
      if (i !== index) return line
      const next = { ...line, [field]: value }
      // A line is a debit or a credit: typing one clears the other.
      if (field === 'debit' && value !== '') next.credit = ''
      if (field === 'credit' && value !== '') next.debit = ''
      return next
    }))
  }

  const debits = lines.reduce((sum, line) => sum + toPaise(line.debit), 0)
  const credits = lines.reduce((sum, line) => sum + toPaise(line.credit), 0)
  const difference = debits - credits
  const filled = lines.filter((line) => line.accountId && (toPaise(line.debit) > 0 || toPaise(line.credit) > 0))
  const ready = !Number.isNaN(difference) && debits > 0 && difference === 0 && filled.length >= 2
    && description.trim() && date

  async function handleSubmit(event) {
    event.preventDefault()
    if (!ready) return
    setSaving(true)
    setError(null)
    try {
      const created = await createJournal({
        date,
        description: description.trim(),
        lines: filled.map((line) => ({
          accountId: Number(line.accountId),
          debit: line.debit === '' ? null : line.debit,
          credit: line.credit === '' ? null : line.credit,
        })),
      })
      navigate(`/journals/${created.id}`, { state: { message: 'Journal posted.' } })
    } catch (err) {
      setError(errorMessage(err))
      setSaving(false)
    }
  }

  if (!canEdit) {
    return <p className="text-sm text-slate-500">You have view-only access.</p>
  }

  return (
    <div className="max-w-4xl">
      <Link to="/journals" className="text-sm text-brand-600 hover:underline">← Manual journals</Link>
      <h1 className="mt-2 text-2xl font-semibold">New manual journal</h1>
      <p className="mt-1 text-sm text-slate-500">
        Opening balances, for example: debit Bank and Cash with what they held, credit Owner’s capital with the total.
      </p>
      <Alert>{error}</Alert>

      <form onSubmit={handleSubmit} noValidate className="mt-5 space-y-5">
        <div className="grid gap-4 rounded-lg border border-slate-200 bg-white p-5 sm:grid-cols-[12rem_1fr]">
          <FormField label="Date" htmlFor="journal-date" required>
            <input id="journal-date" type="date" value={date} onChange={(e) => setDate(e.target.value)} className={inputClass} />
          </FormField>
          <FormField label="Description" htmlFor="journal-description" required>
            <input id="journal-description" value={description} maxLength={200}
              onChange={(e) => setDescription(e.target.value)} placeholder="e.g. Opening balances" className={inputClass} />
          </FormField>
        </div>

        <div className="overflow-x-auto rounded-lg border border-slate-200 bg-white">
          <table className="min-w-full text-sm">
            <thead className="bg-slate-50 text-slate-600">
              <tr>
                <th scope="col" className="px-3 py-2 text-left font-medium">Account</th>
                <th scope="col" className="w-36 min-w-32 px-3 py-2 text-right font-medium">Debit</th>
                <th scope="col" className="w-36 min-w-32 px-3 py-2 text-right font-medium">Credit</th>
                <th scope="col" className="w-12 px-3 py-2"><span className="sr-only">Remove</span></th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {lines.map((line, index) => (
                <tr key={index}>
                  <td className="px-3 py-2">
                    <select value={line.accountId} aria-label={`Account, line ${index + 1}`} className={`${inputClass} min-w-56`}
                      onChange={(e) => change(index, 'accountId', e.target.value)}>
                      <option value="">{accounts ? 'Choose an account' : 'Loading…'}</option>
                      {accounts && ACCOUNT_TYPES.map((type) => (
                        <optgroup key={type.value} label={type.label}>
                          {accounts.filter((a) => a.type === type.value).map((a) => (
                            <option key={a.id} value={a.id}>{a.code} {a.name}</option>
                          ))}
                        </optgroup>
                      ))}
                    </select>
                  </td>
                  <td className="px-3 py-2">
                    <input value={line.debit} inputMode="decimal" aria-label={`Debit, line ${index + 1}`}
                      onChange={(e) => change(index, 'debit', e.target.value)} className={amountClass} />
                  </td>
                  <td className="px-3 py-2">
                    <input value={line.credit} inputMode="decimal" aria-label={`Credit, line ${index + 1}`}
                      onChange={(e) => change(index, 'credit', e.target.value)} className={amountClass} />
                  </td>
                  <td className="px-3 py-2 text-center">
                    {lines.length > 2 && (
                      <button type="button" aria-label={`Remove line ${index + 1}`}
                        onClick={() => setLines((previous) => previous.filter((_, i) => i !== index))}
                        className="text-slate-400 hover:text-red-600">×</button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
            <tfoot className="border-t-2 border-slate-200">
              <tr className="font-semibold">
                <td className="px-3 py-2">
                  <button type="button" onClick={() => setLines((previous) => [...previous, emptyLine()])}
                    disabled={lines.length >= 50} className="text-sm font-normal text-brand-600 hover:underline disabled:opacity-40">
                    + Add a line
                  </button>
                </td>
                <td className="px-3 py-2 text-right tabular-nums" data-testid="total-debit">
                  {Number.isNaN(debits) ? '–' : formatRupees(debits / 100)}
                </td>
                <td className="px-3 py-2 text-right tabular-nums" data-testid="total-credit">
                  {Number.isNaN(credits) ? '–' : formatRupees(credits / 100)}
                </td>
                <td />
              </tr>
            </tfoot>
          </table>
        </div>

        <p role="status" className={`text-sm ${difference === 0 ? 'text-slate-500' : 'text-amber-700'}`}>
          {Number.isNaN(difference) ? 'An amount is not a number.'
            : difference === 0 ? (debits > 0 ? 'Debits equal credits.' : 'Enter the amounts.')
              : `Difference: ${formatRupees(Math.abs(difference) / 100)} more ${difference > 0 ? 'debit' : 'credit'}.`}
        </p>

        <div className="flex items-center gap-3">
          <button type="submit" disabled={!ready || saving}
            className="rounded-md bg-brand-600 px-4 py-2 text-sm font-medium text-white hover:bg-brand-700 disabled:opacity-50">
            {saving ? 'Posting…' : 'Post journal'}
          </button>
          <Link to="/journals" className="rounded-md px-4 py-2 text-sm text-slate-600 hover:bg-slate-100">Cancel</Link>
        </div>
      </form>
    </div>
  )
}
