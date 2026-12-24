import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router'
import { usePermissions } from '../../auth/authContext'
import { errorMessage } from '../../api/errors'
import { createAccount, listAccounts, setAccountActive, updateAccount } from '../../api/ledger'
import Alert from '../../components/Alert'
import { inputClass } from '../../components/form/FormField'
import StatusBadge from '../../components/StatusBadge'
import { ACCOUNT_TYPES, isAppAccount } from '../../constants/accountTypes'
import { formatDate } from '../../utils/dates'
import { formatRupees } from '../../utils/money'

const buttonClass = 'rounded-md border border-slate-300 bg-white px-2.5 py-1 text-xs hover:bg-slate-50'
const EMPTY = { code: '', name: '', type: 'ASSET' }

/**
 * The chart of accounts, by type, with each balance on its normal side (money in the bank
 * and GST owed both show as positive). Every account opens its ledger. Accountants and
 * admins can add accounts and edit or deactivate the ones they added; the app's own
 * accounts (system accounts and each expense category's) are left alone.
 */
export default function AccountsPage() {
  const { canEdit } = usePermissions()
  const [data, setData] = useState(null)
  const [error, setError] = useState(null)
  const [message, setMessage] = useState(null)
  const [draft, setDraft] = useState(EMPTY)
  // The account being edited: { id, code, name } or null.
  const [editing, setEditing] = useState(null)

  const load = useCallback(() => listAccounts().then(setData), [])

  useEffect(() => {
    load().catch((err) => setError(errorMessage(err)))
  }, [load])

  /** Runs one change, then reloads the chart (balances and order come from the server). */
  async function run(action, success) {
    setError(null)
    setMessage(null)
    try {
      await action()
      await load()
      setMessage(success)
      return true
    } catch (err) {
      setError(errorMessage(err))
      return false
    }
  }

  async function handleAdd(event) {
    event.preventDefault()
    const account = { code: draft.code.trim(), name: draft.name.trim(), type: draft.type }
    if (!account.code || !account.name) return
    if (await run(() => createAccount(account), `Added ${account.code} ${account.name}.`)) setDraft(EMPTY)
  }

  async function handleSave(event) {
    event.preventDefault()
    const account = { code: editing.code.trim(), name: editing.name.trim() }
    if (!account.code || !account.name) return
    if (await run(() => updateAccount(editing.id, account), `Saved ${account.code} ${account.name}.`)) setEditing(null)
  }

  function toggle(account) {
    run(() => setAccountActive(account.id, !account.active),
      `${account.name} is now ${account.active ? 'inactive' : 'active'}.`)
  }

  return (
    <div>
      <h1 className="text-2xl font-semibold">Chart of accounts</h1>
      <p className="mt-1 text-sm text-slate-500">
        The ledger’s accounts. Invoices, payments and expenses post to them by themselves; use a{' '}
        <Link to="/journals" className="text-brand-600 hover:underline">manual journal</Link> for anything else.
        {data && ` Balances as of ${formatDate(data.asOf)}.`}
      </p>
      <Alert kind="success">{message}</Alert>
      <Alert>{error}</Alert>
      {!data && !error && <p className="mt-4 text-sm text-slate-500">Loading…</p>}

      {canEdit && data && (
        <form onSubmit={handleAdd} className="mt-5 flex flex-wrap items-end gap-2 rounded-lg border border-slate-200 bg-white p-4">
          <label className="flex w-28 flex-col gap-1 text-sm">
            <span className="text-slate-600">Code</span>
            <input value={draft.code} onChange={(e) => setDraft({ ...draft, code: e.target.value })}
              inputMode="numeric" pattern="[0-9]{3,10}" maxLength={10} placeholder="2500" className={inputClass} />
          </label>
          <label className="flex min-w-48 flex-1 flex-col gap-1 text-sm">
            <span className="text-slate-600">Account name</span>
            <input value={draft.name} onChange={(e) => setDraft({ ...draft, name: e.target.value })}
              maxLength={100} placeholder="e.g. Bank loan" className={inputClass} />
          </label>
          <label className="flex flex-col gap-1 text-sm">
            <span className="text-slate-600">Type</span>
            <select value={draft.type} onChange={(e) => setDraft({ ...draft, type: e.target.value })} className={inputClass}>
              {ACCOUNT_TYPES.map((t) => <option key={t.value} value={t.value}>{t.one}: {t.hint}</option>)}
            </select>
          </label>
          <button type="submit"
            className="rounded-md bg-brand-600 px-4 py-2 text-sm font-medium text-white hover:bg-brand-700">
            Add account
          </button>
        </form>
      )}

      {data && ACCOUNT_TYPES.map((type) => {
        const accounts = data.accounts.filter((a) => a.type === type.value)
        if (accounts.length === 0) return null
        return (
          <section key={type.value} className="mt-6">
            <h2 className="font-medium">{type.label}</h2>
            <div className="mt-2 overflow-hidden rounded-lg border border-slate-200 bg-white">
              <table className="min-w-full text-sm">
                <thead className="bg-slate-50 text-slate-600">
                  <tr>
                    <th scope="col" className="w-28 px-4 py-2 text-left font-medium">Code</th>
                    <th scope="col" className="px-4 py-2 text-left font-medium">Account</th>
                    <th scope="col" className="px-4 py-2 text-right font-medium">Balance</th>
                    {canEdit && <th scope="col" className="w-48 px-4 py-2"><span className="sr-only">Actions</span></th>}
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {accounts.map((account) => editing?.id === account.id ? (
                    <tr key={account.id}>
                      <td colSpan={canEdit ? 4 : 3} className="px-4 py-2">
                        <form onSubmit={handleSave} className="flex flex-wrap gap-2">
                          <input value={editing.code} onChange={(e) => setEditing({ ...editing, code: e.target.value })}
                            aria-label={`Code for ${account.name}`} maxLength={10} className={`${inputClass} w-28`} />
                          <input value={editing.name} onChange={(e) => setEditing({ ...editing, name: e.target.value })}
                            aria-label={`Name for ${account.name}`} maxLength={100} className={`${inputClass} flex-1`} autoFocus />
                          <button type="submit" className={buttonClass}>Save</button>
                          <button type="button" onClick={() => setEditing(null)} className={buttonClass}>Cancel</button>
                        </form>
                      </td>
                    </tr>
                  ) : (
                    <tr key={account.id}>
                      <td className="px-4 py-2 tabular-nums text-slate-500">{account.code}</td>
                      <td className="px-4 py-2">
                        <Link to={`/accounts/${account.id}`}
                          className={`hover:underline ${account.active ? 'text-blue-700' : 'text-slate-400'}`}>
                          {account.name}
                        </Link>
                        {account.systemKey && <span className="ml-2 text-xs text-slate-400">system</span>}
                        {account.expenseCategoryId && <span className="ml-2 text-xs text-slate-400">expense category</span>}
                        {!account.active && <span className="ml-2"><StatusBadge active={false} /></span>}
                      </td>
                      <td className="whitespace-nowrap px-4 py-2 text-right tabular-nums">
                        {formatRupees(account.balance)}
                      </td>
                      {canEdit && (
                        <td className="whitespace-nowrap px-4 py-2 text-right">
                          {!isAppAccount(account) && (
                            <span className="inline-flex gap-2">
                              <button type="button" className={buttonClass} aria-label={`Edit ${account.name}`}
                                onClick={() => setEditing({ id: account.id, code: account.code, name: account.name })}>
                                Edit
                              </button>
                              <button type="button" className={buttonClass} onClick={() => toggle(account)}>
                                {account.active ? 'Deactivate' : 'Activate'}
                              </button>
                            </span>
                          )}
                        </td>
                      )}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>
        )
      })}
    </div>
  )
}
