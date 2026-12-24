import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { listExpenseCategories } from '../../api/expenseCategories'
import { listExpenses } from '../../api/expenses'
import Alert from '../../components/Alert'
import { filterSelectClass, searchInputClass, tdClass, thClass } from '../../components/list/filterClasses'
import ListPageHeader from '../../components/list/ListPageHeader'
import Pagination from '../../components/list/Pagination'
import usePagedList from '../../hooks/usePagedList'
import { formatDate } from '../../utils/dates'
import { formatRupees } from '../../utils/money'
import { expenseName } from './expenseForm'

/** Expenses, newest first, with search, category and date filters (all kept in the URL). */
export default function ExpenseListPage() {
  const list = usePagedList(listExpenses)
  const { rows: expenses, loading, error } = list
  const [categories, setCategories] = useState([])

  useEffect(() => {
    let ignore = false
    listExpenseCategories()
      .then((loaded) => {
        if (!ignore) setCategories(loaded)
      })
      .catch(() => {}) // the filter just stays empty; the list shows its own errors
    return () => {
      ignore = true
    }
  }, [])

  return (
    <div>
      <ListPageHeader title="Expenses" newPath="/expenses/new" newLabel="New expense" />

      <div className="mt-5 flex flex-wrap items-center gap-3">
        <input
          type="search"
          value={list.searchInput}
          onChange={(event) => list.setSearchInput(event.target.value)}
          placeholder="Search description, vendor or reference"
          aria-label="Search expenses"
          className={searchInputClass}
        />
        <select
          value={list.filter('categoryId')}
          onChange={(event) => list.updateParam('categoryId', event.target.value)}
          aria-label="Category"
          className={filterSelectClass}
        >
          <option value="">All categories</option>
          {categories.map((category) => (
            <option key={category.id} value={category.id}>
              {category.name}
            </option>
          ))}
        </select>
        <label className="flex items-center gap-2 text-sm text-slate-600">
          From
          <input
            type="date"
            value={list.filter('from')}
            onChange={(event) => list.updateParam('from', event.target.value)}
            aria-label="From date"
            className={filterSelectClass}
          />
        </label>
        <label className="flex items-center gap-2 text-sm text-slate-600">
          To
          <input
            type="date"
            value={list.filter('to')}
            onChange={(event) => list.updateParam('to', event.target.value)}
            aria-label="To date"
            className={filterSelectClass}
          />
        </label>
        <Link to="/expenses/categories" className="link ml-auto text-sm">
          Manage categories
        </Link>
      </div>

      <Alert>{error}</Alert>

      <div className="card mt-4 overflow-x-auto">
        <table className="min-w-full text-left text-sm">
          <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase tracking-wide text-slate-500">
            <tr>
              <th className={thClass}>Date</th>
              <th className={thClass}>Expense</th>
              <th className={`${thClass} max-md:hidden`}>Category</th>
              <th className={`${thClass} max-md:hidden`}>Vendor</th>
              <th className={`${thClass} text-right max-md:hidden`}>GST</th>
              <th className={`${thClass} text-right`}>Total</th>
            </tr>
          </thead>
          <tbody className={`transition-opacity duration-200 ${loading ? 'opacity-50' : ''}`}>
            {expenses.map((expense) => {
              const gst = Number(expense.cgstAmount) + Number(expense.sgstAmount) + Number(expense.igstAmount)
              return (
                <tr key={expense.id} className="border-b border-slate-100 last:border-0 transition-colors hover:bg-slate-50">
                  <td className={`${tdClass} whitespace-nowrap`}>{formatDate(expense.expenseDate)}</td>
                  <td className={tdClass}>
                    <Link to={`/expenses/${expense.id}`} className="link font-medium">
                      {expenseName(expense)}
                    </Link>
                  </td>
                  <td className={`${tdClass} max-md:hidden`}>{expense.categoryName}</td>
                  <td className={`${tdClass} max-md:hidden`}>{expense.vendorName ?? '—'}</td>
                  <td className={`${tdClass} whitespace-nowrap text-right tabular-nums max-md:hidden`}>
                    {gst > 0 ? formatRupees(gst) : '—'}
                  </td>
                  <td className={`${tdClass} whitespace-nowrap text-right tabular-nums`}>{formatRupees(expense.total)}</td>
                </tr>
              )
            })}

            {!loading && !error && expenses.length === 0 && (
              <tr>
                <td colSpan={6} className="px-4 py-10 text-center text-slate-500">
                  No expenses match these filters.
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
