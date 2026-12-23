import { lazy, Suspense, useEffect, useState } from 'react'
import { Link } from 'react-router'
import { getDashboard } from '../api/reports'
import { errorMessage } from '../api/errors'
import Alert from '../components/Alert'
import { formatDate } from '../utils/dates'
import { formatRupees } from '../utils/money'

// The chart library is large (about 100 KB gzipped), so it is loaded only when the chart
// is drawn, in its own file: the rest of the app, and the cards above it, do not wait for it.
const SalesExpensesChart = lazy(() => import('./dashboard/SalesExpensesChart'))

function Card({ label, value, note }) {
  return (
    <div className="rounded-lg border border-slate-200 bg-white p-4">
      <p className="text-sm text-slate-500">{label}</p>
      <p className="mt-1 text-xl font-semibold tabular-nums">{value}</p>
      {note && <p className="mt-1 text-xs text-slate-500">{note}</p>}
    </div>
  )
}

function Panel({ title, link, children }) {
  return (
    <section className="rounded-lg border border-slate-200 bg-white p-5">
      <div className="flex items-baseline justify-between">
        <h2 className="font-medium">{title}</h2>
        {link}
      </div>
      {children}
    </section>
  )
}

/** The figures that matter today. Sales and profit count issued invoices, before GST. */
export default function DashboardPage() {
  const [dashboard, setDashboard] = useState(null)
  const [error, setError] = useState(null)

  useEffect(() => {
    getDashboard().then(setDashboard).catch((err) => setError(errorMessage(err)))
  }, [])

  if (error) return <><h1 className="text-2xl font-semibold">Dashboard</h1><Alert>{error}</Alert></>
  if (!dashboard) return <p className="text-sm text-slate-500">Loading…</p>

  const d = dashboard
  const fyLabel = `FY ${d.financialYearStart.slice(0, 4)}-${String(Number(d.financialYearStart.slice(0, 4)) + 1).slice(2)}`

  return (
    <div>
      <h1 className="text-2xl font-semibold">Dashboard</h1>
      <p className="mt-1 text-sm text-slate-500">{formatDate(d.today)}. Sales and expenses are before GST.</p>

      <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6">
        <Card label="Receivables" value={formatRupees(d.receivables)} note="Unpaid on issued invoices" />
        <Card label="Overdue" value={formatRupees(d.overdue)}
          note={`${d.overdueCount} ${d.overdueCount === 1 ? 'invoice' : 'invoices'} past due`} />
        <Card label="Sales this month" value={formatRupees(d.salesThisMonth)} />
        <Card label="Received this month" value={formatRupees(d.receivedThisMonth)} />
        <Card label="Expenses this month" value={formatRupees(d.expensesThisMonth)} />
        <Card label={`Profit ${fyLabel}`} value={formatRupees(d.profitThisFinancialYear)} note="Sales minus expenses" />
      </div>

      <div className="mt-6">
        <Panel title="Sales and expenses, last 12 months"
          link={<Link to="/reports?report=profit-and-loss" className="text-sm text-blue-700 hover:underline">Profit and loss</Link>}>
          <Suspense fallback={<div className="h-72" aria-busy="true" />}>
            <SalesExpensesChart months={d.lastTwelveMonths} />
          </Suspense>
        </Panel>
      </div>

      <div className="mt-6 grid gap-6 lg:grid-cols-2">
        <Panel title="Most overdue invoices"
          link={<Link to="/reports?report=receivables-aging" className="text-sm text-blue-700 hover:underline">Aging report</Link>}>
          {d.overdueInvoices.length === 0 ? (
            <p className="mt-3 text-sm text-slate-500">Nothing is overdue.</p>
          ) : (
            <ul className="mt-3 divide-y divide-slate-100 text-sm">
              {d.overdueInvoices.map((invoice) => (
                <li key={invoice.id} className="flex justify-between gap-4 py-2">
                  <span>
                    <Link to={`/invoices/${invoice.id}`} className="font-medium text-blue-700 hover:underline">
                      {invoice.invoiceNumber}
                    </Link>{' '}
                    {invoice.customerName}
                    <span className="block text-xs text-slate-500">
                      Due {formatDate(invoice.dueDate)} · {invoice.daysOverdue} {invoice.daysOverdue === 1 ? 'day' : 'days'} late
                    </span>
                  </span>
                  <span className="tabular-nums">{formatRupees(invoice.balanceDue)}</span>
                </li>
              ))}
            </ul>
          )}
        </Panel>

        <Panel title="Recent payments"
          link={<Link to="/payments" className="text-sm text-blue-700 hover:underline">All payments</Link>}>
          {d.recentPayments.length === 0 ? (
            <p className="mt-3 text-sm text-slate-500">No payments yet.</p>
          ) : (
            <ul className="mt-3 divide-y divide-slate-100 text-sm">
              {d.recentPayments.map((payment) => (
                <li key={payment.id} className="flex justify-between gap-4 py-2">
                  <span>
                    <Link to={`/payments/${payment.id}`} className="font-medium text-blue-700 hover:underline">
                      {payment.customerName}
                    </Link>
                    <span className="block text-xs text-slate-500">{formatDate(payment.paymentDate)}</span>
                  </span>
                  <span className="tabular-nums">{formatRupees(payment.amount)}</span>
                </li>
              ))}
            </ul>
          )}
        </Panel>
      </div>
    </div>
  )
}
