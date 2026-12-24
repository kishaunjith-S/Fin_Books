import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { listAuditEvents } from '../../api/audit'
import { errorMessage } from '../../api/errors'
import Alert from '../../components/Alert'
import Pagination from '../../components/list/Pagination'
import { formatDateTime } from '../../utils/dates'

// Where each kind of record is shown. A record that was deleted has no page any more.
const PAGES = {
  INVOICE: (id) => `/invoices/${id}`,
  PAYMENT: (id) => `/payments/${id}`,
  EXPENSE: (id) => `/expenses/${id}`,
  JOURNAL: (id) => `/journals/${id}`,
  ACCOUNT: (id) => `/accounts/${id}`,
  MEMBER: () => '/team',
  INVITATION: () => '/team',
}

function pageFor(event) {
  if (event.action.endsWith('_DELETED') || event.action === 'MEMBER_REMOVED' || event.entityId == null) return null
  return PAGES[event.entityType]?.(event.entityId) ?? null
}

/** /activity: the organization's audit log, newest first. Admins only (the API refuses others). */
export default function ActivityPage() {
  const [page, setPage] = useState(0)
  const [result, setResult] = useState({ page: null, data: null, error: null })

  useEffect(() => {
    let ignore = false
    listAuditEvents({ page })
      .then((data) => !ignore && setResult({ page, data, error: null }))
      .catch((err) => !ignore && setResult({ page, data: null, error: errorMessage(err) }))
    return () => { ignore = true }
  }, [page])

  const { data, error } = result
  return (
    <div>
      <h1 className="text-2xl font-semibold text-slate-900">Activity</h1>
      <p className="mt-1 max-w-3xl text-sm text-slate-500">
        Every change that matters, who made it and when: invoices issued or voided, payments, expenses, journals,
        accounts, the team and the organization’s details. Nothing here can be edited.
      </p>
      <Alert>{error}</Alert>

      {/* A feed, not a table: what happened comes first and wraps on a narrow screen. */}
      <div className="mt-4 rounded-lg border border-slate-200 bg-white">
        {result.page !== page && !error && <p className="px-4 py-3 text-sm text-slate-500">Loading…</p>}
        {result.page === page && data?.content.length === 0 && (
          <p className="px-4 py-6 text-center text-sm text-slate-500">No activity yet.</p>
        )}
        {result.page === page && data?.content.length > 0 && (
          <ul className="divide-y divide-slate-100">
            {data.content.map((event) => {
              const to = pageFor(event)
              return (
                <li key={event.id} className="px-4 py-3 text-sm">
                  <p className="text-slate-900">
                    {to ? <Link to={to} className="text-blue-700 hover:underline">{event.summary}</Link> : event.summary}
                  </p>
                  <p className="mt-0.5 text-xs text-slate-500">
                    {event.userName ?? 'A deleted user'} · {formatDateTime(event.createdAt)}
                  </p>
                </li>
              )
            })}
          </ul>
        )}
      </div>
      <Pagination data={data} onPageChange={setPage} />
    </div>
  )
}
