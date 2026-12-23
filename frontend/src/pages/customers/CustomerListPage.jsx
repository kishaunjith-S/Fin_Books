import { useEffect, useState } from 'react'
import { Link, useLocation, useSearchParams } from 'react-router'
import { listCustomers } from '../../api/customers'
import { errorMessage } from '../../api/errors'
import StatusBadge from '../../components/StatusBadge'
import useDebouncedValue from '../../hooks/useDebouncedValue'

const PAGE_SIZE = 20

/**
 * Customer list with search, filters and paging.
 * The filters live in the URL (?search=acme&active=true&page=1), so a filtered
 * view survives a refresh and can be bookmarked or shared.
 */
export default function CustomerListPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  // A one-off message passed by the form after saving or deleting ("Saved ...").
  const flashMessage = useLocation().state?.message
  const type = searchParams.get('type') ?? ''
  const active = searchParams.get('active') ?? ''
  const page = Number(searchParams.get('page') ?? 0)

  // The search box updates on every keystroke; the URL (and the request) only after a pause.
  const [searchInput, setSearchInput] = useState(searchParams.get('search') ?? '')
  const search = useDebouncedValue(searchInput.trim())

  // The last answer from the server, tagged with the filters it was for.
  // "Loading" is not stored: it is true whenever the answer is for different filters
  // than the ones in the URL now. The previous rows stay visible (dimmed) meanwhile.
  const [result, setResult] = useState({ key: null, data: null, error: null })

  // Change one filter in the URL. Any filter change goes back to the first page.
  function updateParam(key, value) {
    setSearchParams((previous) => {
      const next = new URLSearchParams(previous)
      if (value === '' || value === null) next.delete(key)
      else next.set(key, value)
      if (key !== 'page') next.delete('page')
      return next
    })
  }

  // Copy the debounced search text into the URL.
  useEffect(() => {
    if ((searchParams.get('search') ?? '') !== search) updateParam('search', search)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [search])

  const urlSearch = searchParams.get('search') ?? ''
  const queryKey = searchParams.toString()

  // Fetch whenever the URL filters change.
  useEffect(() => {
    // "ignore" stops a slow, older response from overwriting a newer one.
    let ignore = false

    listCustomers({ search: urlSearch, type, active, page, size: PAGE_SIZE })
      .then((pageResponse) => {
        if (!ignore) setResult({ key: queryKey, data: pageResponse, error: null })
      })
      .catch((err) => {
        if (!ignore) setResult((previous) => ({ ...previous, key: queryKey, error: errorMessage(err) }))
      })

    return () => {
      ignore = true
    }
  }, [queryKey, urlSearch, type, active, page])

  const loading = result.key !== queryKey
  const { data, error } = result
  const customers = data?.content ?? []
  const first = data && data.totalElements > 0 ? data.page * data.size + 1 : 0
  const last = data ? data.page * data.size + customers.length : 0

  return (
    <div>
      <div className="flex items-center justify-between">
        <h1 className="text-2xl font-semibold">Customers</h1>
        <Link
          to="/customers/new"
          className="rounded-md bg-brand-600 px-4 py-2 text-sm font-medium text-white hover:bg-brand-700"
        >
          New customer
        </Link>
      </div>

      {flashMessage && (
        <p role="status" className="mt-4 rounded-md bg-emerald-50 px-4 py-3 text-sm text-emerald-800">
          {flashMessage}
        </p>
      )}

      {/* Filters */}
      <div className="mt-5 flex flex-wrap gap-3">
        <input
          type="search"
          value={searchInput}
          onChange={(event) => setSearchInput(event.target.value)}
          placeholder="Search name, email, phone, GSTIN"
          aria-label="Search customers"
          className="w-72 rounded-md border border-slate-300 bg-white px-3 py-2 text-sm focus:border-brand-600 focus:outline-none"
        />
        <select
          value={type}
          onChange={(event) => updateParam('type', event.target.value)}
          aria-label="Customer type"
          className="rounded-md border border-slate-300 bg-white px-3 py-2 text-sm"
        >
          <option value="">All types</option>
          <option value="BUSINESS">Business</option>
          <option value="INDIVIDUAL">Individual</option>
        </select>
        <select
          value={active}
          onChange={(event) => updateParam('active', event.target.value)}
          aria-label="Status"
          className="rounded-md border border-slate-300 bg-white px-3 py-2 text-sm"
        >
          <option value="">All statuses</option>
          <option value="true">Active</option>
          <option value="false">Inactive</option>
        </select>
      </div>

      {error && (
        <p role="alert" className="mt-4 rounded-md bg-red-50 px-4 py-3 text-sm text-red-700">
          {error}
        </p>
      )}

      {/* Table */}
      <div className="mt-4 overflow-x-auto rounded-lg border border-slate-200 bg-white">
        <table className="min-w-full text-left text-sm">
          <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase tracking-wide text-slate-500">
            <tr>
              <th className="px-4 py-3 font-medium">Name</th>
              <th className="px-4 py-3 font-medium">Email</th>
              <th className="px-4 py-3 font-medium">Phone</th>
              <th className="px-4 py-3 font-medium">GSTIN</th>
              <th className="px-4 py-3 text-right font-medium">Terms</th>
              <th className="px-4 py-3 font-medium">Status</th>
            </tr>
          </thead>
          <tbody className={loading ? 'opacity-50' : undefined}>
            {customers.map((customer) => (
              <tr key={customer.id} className="border-b border-slate-100 last:border-0 hover:bg-slate-50">
                <td className="px-4 py-3">
                  <Link to={`/customers/${customer.id}`} className="font-medium text-brand-700 hover:underline">
                    {customer.displayName}
                  </Link>
                  {customer.companyName && (
                    <div className="text-xs text-slate-500">{customer.companyName}</div>
                  )}
                </td>
                <td className="px-4 py-3">{customer.email ?? '—'}</td>
                <td className="px-4 py-3">{customer.phone ?? '—'}</td>
                <td className="px-4 py-3 font-mono text-xs">{customer.gstin ?? '—'}</td>
                <td className="px-4 py-3 text-right">{customer.paymentTermsDays} days</td>
                <td className="px-4 py-3">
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

      {/* Paging */}
      {data && data.totalElements > 0 && (
        <div className="mt-3 flex items-center justify-between text-sm text-slate-600">
          <span>
            {first}–{last} of {data.totalElements}
          </span>
          <div className="flex gap-2">
            <button
              type="button"
              onClick={() => updateParam('page', String(page - 1))}
              disabled={page === 0}
              className="rounded-md border border-slate-300 bg-white px-3 py-1.5 disabled:opacity-40"
            >
              Previous
            </button>
            <button
              type="button"
              onClick={() => updateParam('page', String(page + 1))}
              disabled={page + 1 >= data.totalPages}
              className="rounded-md border border-slate-300 bg-white px-3 py-1.5 disabled:opacity-40"
            >
              Next
            </button>
          </div>
        </div>
      )}
    </div>
  )
}

