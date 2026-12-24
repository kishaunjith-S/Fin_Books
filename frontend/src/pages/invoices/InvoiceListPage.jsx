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

      {/* On a phone each invoice is a two-line row (number and balance, then customer and status):
          the same cells, rearranged by CSS grid, with the header row hidden. */}
      <div className="card mt-4 overflow-x-auto">
        <table className="min-w-full text-left text-sm max-md:block">
          <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase tracking-wide text-slate-500 max-md:hidden">
            <tr>
              <th className={thClass}>Number</th>
              <th className={`${thClass} max-md:hidden`}>Date</th>
              <th className={thClass}>Customer</th>
              <th className={`${thClass} max-md:hidden`}>Due date</th>
              <th className={thClass}>Status</th>
              <th className={`${thClass} text-right max-md:hidden`}>Total</th>
              <th className={`${thClass} text-right`}>Balance due</th>
            </tr>
          </thead>
          <tbody className={`transition-opacity duration-200 max-md:block ${loading ? 'opacity-50' : ''}`}>
            {invoices.map((invoice) => (
              <tr key={invoice.id} className="border-b border-slate-100 last:border-0 transition-colors hover:bg-slate-50
                max-md:grid max-md:grid-cols-[1fr_auto] max-md:gap-x-3 max-md:gap-y-1 max-md:px-4 max-md:py-3">
                <td className={`${tdClass} whitespace-nowrap max-md:order-1 max-md:p-0`}>
                  {/* A draft has no number yet: numbers are given out only when issuing. */}
                  <Link to={`/invoices/${invoice.id}`} className="link font-medium">
                    {invoice.invoiceNumber ?? <span className="italic">Draft #{invoice.id}</span>}
                  </Link>
                </td>
                <td className={`${tdClass} whitespace-nowrap max-md:hidden`}>{formatDate(invoice.invoiceDate)}</td>
                <td className={`${tdClass} max-md:order-3 max-md:truncate max-md:text-slate-500 max-md:p-0`}>{invoice.customerName}</td>
                <td className={`${tdClass} whitespace-nowrap max-md:hidden`}>{formatDate(invoice.dueDate)}</td>
                <td className={`${tdClass} max-md:order-4 max-md:text-right max-md:p-0`}>
                  <InvoiceStatusBadge invoice={invoice} />
                </td>
                <td className={`${tdClass} whitespace-nowrap text-right tabular-nums max-md:hidden`}>
                  {formatRupees(invoice.total)}
                </td>
                <td className={`${tdClass} whitespace-nowrap text-right tabular-nums max-md:order-2 max-md:font-semibold max-md:p-0`}>
                  {/* Nothing is owed on a draft (not sent yet) or a void invoice. */}
                  {invoice.status === 'DRAFT' || invoice.status === 'VOID' ? '—' : formatRupees(invoice.balanceDue)}
                </td>
              </tr>
            ))}

            {!loading && !error && invoices.length === 0 && (
              <tr className="max-md:block">
                <td colSpan={7} className="px-4 py-10 text-center text-slate-500 max-md:block">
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
