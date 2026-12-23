import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { errorMessage } from '../../api/errors'
import { listAccounts } from '../../api/ledger'
import Alert from '../../components/Alert'
import { ACCOUNT_TYPES } from '../../constants/accountTypes'
import { formatDate } from '../../utils/dates'
import { formatRupees } from '../../utils/money'

/**
 * The chart of accounts, by type, with each balance on its normal side (money in the bank
 * and GST owed both show as positive). Every account opens its ledger.
 */
export default function AccountsPage() {
  const [data, setData] = useState(null)
  const [error, setError] = useState(null)

  useEffect(() => {
    listAccounts().then(setData).catch((err) => setError(errorMessage(err)))
  }, [])

  return (
    <div>
      <h1 className="text-2xl font-semibold">Chart of accounts</h1>
      <p className="mt-1 text-sm text-slate-500">
        The ledger’s accounts. Invoices, payments and expenses post to them by themselves.
        {data && ` Balances as of ${formatDate(data.asOf)}.`}
      </p>
      <Alert>{error}</Alert>
      {!data && !error && <p className="mt-4 text-sm text-slate-500">Loading…</p>}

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
                    <th scope="col" className="w-24 px-4 py-2 text-left font-medium">Code</th>
                    <th scope="col" className="px-4 py-2 text-left font-medium">Account</th>
                    <th scope="col" className="px-4 py-2 text-right font-medium">Balance</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {accounts.map((account) => (
                    <tr key={account.id}>
                      <td className="px-4 py-2 tabular-nums text-slate-500">{account.code}</td>
                      <td className="px-4 py-2">
                        <Link to={`/accounts/${account.id}`} className="text-blue-700 hover:underline">
                          {account.name}
                        </Link>
                        {account.systemKey && <span className="ml-2 text-xs text-slate-400">system</span>}
                      </td>
                      <td className="whitespace-nowrap px-4 py-2 text-right tabular-nums">
                        {formatRupees(account.balance)}
                      </td>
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
