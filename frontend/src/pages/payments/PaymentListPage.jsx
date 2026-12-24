import { Link } from 'react-router'
import { listPayments } from '../../api/payments'
import Alert from '../../components/Alert'
import { filterSelectClass, searchInputClass, tdClass, thClass } from '../../components/list/filterClasses'
import ListPageHeader from '../../components/list/ListPageHeader'
import Pagination from '../../components/list/Pagination'
import { PAYMENT_MODE_LABELS, PAYMENT_MODES } from '../../constants/paymentModes'
import usePagedList from '../../hooks/usePagedList'
import { formatDate } from '../../utils/dates'
import { formatRupees } from '../../utils/money'

/** Payments received, newest first, with search, mode filter and paging (all kept in the URL). */
export default function PaymentListPage() {
  const list = usePagedList(listPayments)
  const { rows: payments, loading, error } = list

  return (
    <div>
      <ListPageHeader title="Payments received" newPath="/payments/new" newLabel="Record payment" />

      <div className="mt-5 flex flex-wrap gap-3">
        <input
          type="search"
          value={list.searchInput}
          onChange={(event) => list.setSearchInput(event.target.value)}
          placeholder="Search customer or reference"
          aria-label="Search payments"
          className={searchInputClass}
        />
        <select
          value={list.filter('mode')}
          onChange={(event) => list.updateParam('mode', event.target.value)}
          aria-label="Mode"
          className={filterSelectClass}
        >
          <option value="">All modes</option>
          {PAYMENT_MODES.map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
      </div>

      <Alert>{error}</Alert>

      <div className="card mt-4 overflow-x-auto">
        <table className="min-w-full text-left text-sm">
          <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase tracking-wide text-slate-500">
            <tr>
              <th className={thClass}>Payment</th>
              <th className={`${thClass} max-md:hidden`}>Date</th>
              <th className={thClass}>Customer</th>
              <th className={`${thClass} max-md:hidden`}>Mode</th>
              <th className={`${thClass} max-md:hidden`}>Reference</th>
              <th className={`${thClass} text-right`}>Amount</th>
            </tr>
          </thead>
          <tbody className={`transition-opacity duration-200 ${loading ? 'opacity-50' : ''}`}>
            {payments.map((payment) => (
              <tr key={payment.id} className="border-b border-slate-100 last:border-0 transition-colors hover:bg-slate-50">
                <td className={tdClass}>
                  <Link to={`/payments/${payment.id}`} className="link font-medium">
                    Payment #{payment.id}
                  </Link>
                </td>
                <td className={`${tdClass} whitespace-nowrap max-md:hidden`}>{formatDate(payment.paymentDate)}</td>
                <td className={tdClass}>{payment.customerName}</td>
                <td className={`${tdClass} max-md:hidden`}>{PAYMENT_MODE_LABELS[payment.mode]}</td>
                <td className={`${tdClass} font-mono text-xs max-md:hidden`}>{payment.reference ?? '—'}</td>
                <td className={`${tdClass} whitespace-nowrap text-right tabular-nums`}>
                  {formatRupees(payment.amount)}
                </td>
              </tr>
            ))}

            {!loading && !error && payments.length === 0 && (
              <tr>
                <td colSpan={6} className="px-4 py-10 text-center text-slate-500">
                  No payments match these filters.
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>

      <Pagination data={list.data} onPageChange={(page) => list.updateParam('page', String(page))} />
    </div>
  )
}
