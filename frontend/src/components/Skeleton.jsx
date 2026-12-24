/**
 * Grey shimmering bars where content is about to appear, so the page keeps its shape while
 * data loads instead of jumping. Screen readers hear "Loading…" (role="status").
 */
export function Skeleton({ className = '' }) {
  return <div aria-hidden="true" className={`skeleton ${className}`} />
}

/** A table-shaped placeholder: a header bar and some rows. */
export function TableSkeleton({ rows = 6, label = 'Loading…' }) {
  return (
    <div role="status" className="card mt-4 overflow-hidden">
      <span className="sr-only">{label}</span>
      <div className="border-b border-slate-200 bg-slate-50 px-4 py-3"><Skeleton className="h-3 w-1/3" /></div>
      <div className="divide-y divide-slate-100">
        {Array.from({ length: rows }, (_, i) => (
          <div key={i} className="flex items-center gap-6 px-4 py-3.5">
            <Skeleton className="h-3 w-24" />
            <Skeleton className="h-3 flex-1" />
            <Skeleton className="h-3 w-20" />
          </div>
        ))}
      </div>
    </div>
  )
}

/** Placeholder for a page of cards (the dashboard, a record). */
export function PageSkeleton({ label = 'Loading…' }) {
  return (
    <div role="status">
      <span className="sr-only">{label}</span>
      <Skeleton className="h-7 w-48" />
      <Skeleton className="mt-2 h-4 w-72" />
      <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-6">
        {Array.from({ length: 6 }, (_, i) => <div key={i} className="card p-4"><Skeleton className="h-3 w-20" /><Skeleton className="mt-3 h-6 w-28" /></div>)}
      </div>
      <div className="card mt-6 p-5"><Skeleton className="h-4 w-56" /><Skeleton className="mt-4 h-64 w-full" /></div>
    </div>
  )
}

/** Placeholder for one record (an invoice, a payment, a form). */
export function RecordSkeleton({ label = 'Loading…' }) {
  return (
    <div role="status">
      <span className="sr-only">{label}</span>
      <Skeleton className="h-4 w-24" />
      <Skeleton className="mt-3 h-7 w-56" />
      <div className="card mt-5 space-y-4 p-6">
        <Skeleton className="h-5 w-1/3" />
        <Skeleton className="h-4 w-2/3" />
        <Skeleton className="h-4 w-1/2" />
        <Skeleton className="mt-6 h-32 w-full" />
      </div>
    </div>
  )
}
