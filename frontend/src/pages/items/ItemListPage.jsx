import { Link } from 'react-router'
import { listItems } from '../../api/items'
import Alert from '../../components/Alert'
import { filterSelectClass, searchInputClass, tdClass, thClass } from '../../components/list/filterClasses'
import ListPageHeader from '../../components/list/ListPageHeader'
import Pagination from '../../components/list/Pagination'
import StatusBadge from '../../components/StatusBadge'
import usePagedList from '../../hooks/usePagedList'
import { formatRupees } from '../../utils/money'

const TYPE_LABELS = { GOODS: 'Goods', SERVICE: 'Service' }

/** Item list with search, type and status filters, and paging (all kept in the URL). */
export default function ItemListPage() {
  const list = usePagedList(listItems)
  const { rows: items, loading, error } = list

  return (
    <div>
      <ListPageHeader title="Items" newPath="/items/new" newLabel="New item" />

      <div className="mt-5 flex flex-wrap gap-3">
        <input
          type="search"
          value={list.searchInput}
          onChange={(event) => list.setSearchInput(event.target.value)}
          placeholder="Search name, SKU, HSN/SAC"
          aria-label="Search items"
          className={searchInputClass}
        />
        <select
          value={list.filter('type')}
          onChange={(event) => list.updateParam('type', event.target.value)}
          aria-label="Item type"
          className={filterSelectClass}
        >
          <option value="">All types</option>
          <option value="GOODS">Goods</option>
          <option value="SERVICE">Services</option>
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

      <div className="mt-4 overflow-x-auto rounded-lg border border-slate-200 bg-white">
        <table className="min-w-full text-left text-sm">
          <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase tracking-wide text-slate-500">
            <tr>
              <th className={thClass}>Name</th>
              <th className={thClass}>Type</th>
              <th className={thClass}>SKU</th>
              <th className={thClass}>HSN/SAC</th>
              <th className={`${thClass} text-right`}>Price</th>
              <th className={`${thClass} text-right`}>GST</th>
              <th className={thClass}>Status</th>
            </tr>
          </thead>
          <tbody className={loading ? 'opacity-50' : undefined}>
            {items.map((item) => (
              <tr key={item.id} className="border-b border-slate-100 last:border-0 hover:bg-slate-50">
                <td className={tdClass}>
                  <Link to={`/items/${item.id}`} className="font-medium text-brand-700 hover:underline">
                    {item.name}
                  </Link>
                  {item.unit && <div className="text-xs text-slate-500">per {item.unit}</div>}
                </td>
                <td className={tdClass}>{TYPE_LABELS[item.itemType]}</td>
                <td className={tdClass}>{item.sku ?? '—'}</td>
                <td className={`${tdClass} font-mono text-xs`}>{item.hsnSacCode ?? '—'}</td>
                <td className={`${tdClass} whitespace-nowrap text-right tabular-nums`}>
                  {formatRupees(item.sellingPrice)}
                </td>
                <td className={`${tdClass} whitespace-nowrap text-right`}>{item.gstRate}%</td>
                <td className={tdClass}>
                  <StatusBadge active={item.active} />
                </td>
              </tr>
            ))}

            {!loading && !error && items.length === 0 && (
              <tr>
                <td colSpan={7} className="px-4 py-10 text-center text-slate-500">
                  No items match these filters.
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
