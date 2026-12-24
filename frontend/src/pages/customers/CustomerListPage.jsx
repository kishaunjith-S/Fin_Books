import { Link } from 'react-router'
import { listCustomers } from '../../api/customers'
import Alert from '../../components/Alert'
import { filterSelectClass, searchInputClass, tdClass, thClass } from '../../components/list/filterClasses'
import ListPageHeader from '../../components/list/ListPageHeader'
import Pagination from '../../components/list/Pagination'
import StatusBadge from '../../components/StatusBadge'
import usePagedList from '../../hooks/usePagedList'

/** Customer list with search, type and status filters, and paging (all kept in the URL). */
export default function CustomerListPage() {
  const list = usePagedList(listCustomers)
  const { rows: customers, loading, error } = list

  return (
    <div>
      <ListPageHeader title="Customers" newPath="/customers/new" newLabel="New customer" />

      <div className="mt-5 flex flex-wrap gap-3">
        <input
          type="search"
          value={list.searchInput}
          onChange={(event) => list.setSearchInput(event.target.value)}
          placeholder="Search name, email, phone, GSTIN"
          aria-label="Search customers"
          className={searchInputClass}
        />
        <select
          value={list.filter('type')}
          onChange={(event) => list.updateParam('type', event.target.value)}
          aria-label="Customer type"
          className={filterSelectClass}
        >
          <option value="">All types</option>
          <option value="BUSINESS">Business</option>
          <option value="INDIVIDUAL">Individual</option>
        </select>
        <select
          value={list.filter('active')}
          onChange={(event) => list.updateParam('active', event.target.value)}
          aria-label="Status"
          className={filterSelectClass}
        >
          <option value="">All statuses</option>
          <option value="true">Active</option>
          <option value="false">Inactive</option>
        </select>
      </div>

      <Alert>{error}</Alert>

      <div className="card mt-4 overflow-x-auto">
        <table className="min-w-full text-left text-sm">
          <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase tracking-wide text-slate-500">
            <tr>
              <th className={thClass}>Name</th>
              <th className={`${thClass} max-md:hidden`}>Email</th>
              <th className={thClass}>Phone</th>
              <th className={`${thClass} max-md:hidden`}>GSTIN</th>
              <th className={`${thClass} text-right max-md:hidden`}>Terms</th>
              <th className={thClass}>Status</th>
            </tr>
          </thead>
          <tbody className={`transition-opacity duration-200 ${loading ? 'opacity-50' : ''}`}>
            {customers.map((customer) => (
              <tr key={customer.id} className="border-b border-slate-100 last:border-0 transition-colors hover:bg-slate-50">
                <td className={tdClass}>
                  <Link to={`/customers/${customer.id}`} className="link font-medium">
                    {customer.displayName}
                  </Link>
                  {customer.companyName && <div className="text-xs text-slate-500">{customer.companyName}</div>}
                </td>
                <td className={`${tdClass} max-md:hidden`}>{customer.email ?? '—'}</td>
                <td className={tdClass}>{customer.phone ?? '—'}</td>
                <td className={`${tdClass} font-mono text-xs max-md:hidden`}>{customer.gstin ?? '—'}</td>
                <td className={`${tdClass} whitespace-nowrap text-right max-md:hidden`}>{customer.paymentTermsDays} days</td>
                <td className={tdClass}>
                  <StatusBadge active={customer.active} />
                </td>
              </tr>
            ))}

            {!loading && !error && customers.length === 0 && (
              <tr>
                <td colSpan={6} className="px-4 py-10 text-center text-slate-500">
                  No customers match these filters.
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
