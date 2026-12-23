import { Link } from 'react-router'
import { listInvoices } from '../../api/invoices'
import Alert from '../../components/Alert'
import InvoiceStatusBadge from '../../components/InvoiceStatusBadge'
import { filterSelectClass, searchInputClass, tdClass, thClass } from '../../components/list/filterClasses'
import ListPageHeader from '../../components/list/ListPageHeader'
import Pagination from '../../components/list/Pagination'
import usePagedList from '../../hooks/usePagedList'
import { formatDate } from '../../utils/dates'
import { formatRupees } from '../../utils/money'
import { STATUS_LABELS } from './invoiceStatus'

/** Invoice list, newest first, with search, status filter and paging (all kept in the URL). */
export default function InvoiceListPage() {
  const list = usePagedList(listInvoices)
  const { rows: invoices, loading, error } = list

  return (
    <div>
      <ListPageHeader title="Invoices" newPath="/invoices/new" newLabel="New invoice" />

      <div className="mt-5 flex flex-wrap gap-3">
        <input
          type="search"
          value={list.searchInput}
          onChange={(event) => list.setSearchInput(event.target.value)}
          placeholder="Search number or customer"
          aria-label="Search invoices"
          className={searchInputClass}
        />
        <select
          value={list.filter('status')}
          onChange={(event) => list.updateParam('status', event.target.value)}
          aria-label="Status"
          className={filterSelectClass}
        >
          <option value="">All statuses</option>
          {Object.entries(STATUS_LABELS).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
      </div>

      <Alert>{error}</Alert>

      <div className="mt-4 overflow-x-auto rounded-lg border border-slate-200 bg-white">
        <table className="min-w-full text-left text-sm">
          <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase tracking-wide text-slate-500">
            <tr>
              <th className={thClass}>Number</th>
              <th className={thClass}>Date</th>
              <th className={thClass}>Customer</th>
              <th className={thClass}>Due date</th>
              <th className={thClass}>Status</th>
              <th className={`${thClass} text-right`}>Total</th>
              <th className={`${thClass} text-right`}>Balance due</th>
            </tr>
          </thead>
          <tbody className={loading ? 'opacity-50' : undefined}>
            {invoices.map((invoice) => (
              <tr key={invoice.id} className="border-b border-slate-100 last:border-0 hover:bg-slate-50">
                <td className={tdClass}>
                  {/* A draft has no number yet: numbers are given out only when issuing. */}
                  <Link to={`/invoices/${invoice.id}`} className="font-medium text-brand-700 hover:underline">
                    {invoice.invoiceNumber ?? <span className="italic">Draft #{invoice.id}</span>}
                  </Link>
                </td>
                <td className={`${tdClass} whitespace-nowrap`}>{formatDate(invoice.invoiceDate)}</td>
                <td className={tdClass}>{invoice.customerName}</td>
                <td className={`${tdClass} whitespace-nowrap`}>{formatDate(invoice.dueDate)}</td>
                <td className={tdClass}>
                  <InvoiceStatusBadge invoice={invoice} />
                </td>
                <td className={`${tdClass} whitespace-nowrap text-right tabular-nums`}>
                  {formatRupees(invoice.total)}
                </td>
                <td className={`${tdClass} whitespace-nowrap text-right tabular-nums`}>
                  {/* Nothing is owed on a draft (not sent yet) or a void invoice. */}
                  {invoice.status === 'DRAFT' || invoice.status === 'VOID' ? '—' : formatRupees(invoice.balanceDue)}
                </td>
              </tr>
            ))}

            {!loading && !error && invoices.length === 0 && (
              <tr>
                <td colSpan={7} className="px-4 py-10 text-center text-slate-500">
                  No invoices match these filters.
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
