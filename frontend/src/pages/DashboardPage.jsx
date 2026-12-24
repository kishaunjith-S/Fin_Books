import { AlertTriangle, ArrowDownLeft, CalendarClock, FileText, PiggyBank, Receipt, TrendingUp } from 'lucide-react'
import { lazy, Suspense, useEffect, useState } from 'react'
import { Link } from 'react-router'
import { getDashboard } from '../api/reports'
import { errorMessage } from '../api/errors'
import Alert from '../components/Alert'
import { PageSkeleton, Skeleton } from '../components/Skeleton'
import { formatDate } from '../utils/dates'
import { formatRupees } from '../utils/money'

// The chart library is large (about 100 KB gzipped), so it is loaded only when the chart
// is drawn, in its own file: the rest of the app, and the cards above it, do not wait for it.
const SalesExpensesChart = lazy(() => import('./dashboard/SalesExpensesChart'))

// The icon chip's colours per card. Each tone is a tint and its text colour, both re-pointed in dark mode.
const TONES = {
  brand: 'bg-brand-50 text-link',
  red: 'bg-red-50 text-red-600',
  emerald: 'bg-emerald-50 text-emerald-700',
  amber: 'bg-amber-50 text-amber-700',
  sky: 'bg-sky-50 text-sky-700',
}

function Card({ label, value, note, icon: Icon, tone = 'brand', to }) {
  const body = (
    <>
      <span aria-hidden="true" className={`absolute right-4 top-4 grid size-9 place-items-center rounded-lg ${TONES[tone]}`}>
        <Icon className="size-[18px]" strokeWidth={2} />
      </span>
      <p className="pr-10 text-sm font-medium text-slate-500">{label}</p>
      <p className="mt-2 text-[22px] font-semibold tracking-tight text-slate-900 tabular-nums">{value}</p>
      {note && <p className="mt-1 text-xs text-slate-500">{note}</p>}
    </>
  )
  const classes = 'card relative block p-4'
  return to
    ? <Link to={to} className={`${classes} card-hover`}>{body}</Link>
    : <div className={classes}>{body}</div>
}

function Panel({ title, link, children }) {
  return (
    <section className="card p-5">
      <div className="flex items-baseline justify-between">
        <h2 className="font-semibold text-slate-900">{title}</h2>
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

  if (error) return <><h1 className="text-2xl font-semibold tracking-tight text-slate-900">Dashboard</h1><Alert>{error}</Alert></>
  if (!dashboard) return <PageSkeleton />

  const d = dashboard
  const fyLabel = `FY ${d.financialYearStart.slice(0, 4)}-${String(Number(d.financialYearStart.slice(0, 4)) + 1).slice(2)}`

  return (
    <div>
      <h1 className="text-2xl font-semibold tracking-tight text-slate-900">Dashboard</h1>
      <p className="mt-1 text-sm text-slate-500">{formatDate(d.today)}. Sales and expenses are before GST.</p>

      <div className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-6">
        <Card label="Receivables" value={formatRupees(d.receivables)} note="Unpaid on issued invoices"
          icon={FileText} tone="brand" to="/invoices" />
        <Card label="Overdue" value={formatRupees(d.overdue)} icon={AlertTriangle} tone="red" to="/reports?report=receivables-aging"
          note={`${d.overdueCount} ${d.overdueCount === 1 ? 'invoice' : 'invoices'} past due`} />
        <Card label="Sales this month" value={formatRupees(d.salesThisMonth)} icon={TrendingUp} tone="sky" />
        <Card label="Received this month" value={formatRupees(d.receivedThisMonth)} icon={ArrowDownLeft} tone="emerald" to="/payments" />
        <Card label="Expenses this month" value={formatRupees(d.expensesThisMonth)} icon={Receipt} tone="amber" to="/expenses" />
        <Card label={`Profit ${fyLabel}`} value={formatRupees(d.profitThisFinancialYear)} note="Sales minus expenses"
          icon={PiggyBank} tone="emerald" to="/reports?report=profit-and-loss" />
      </div>

      <div className="mt-6">
        <Panel title="Sales and expenses, last 12 months"
          link={<Link to="/reports?report=profit-and-loss" className="link text-sm">Profit and loss</Link>}>
          <Suspense fallback={<Skeleton className="mt-4 h-72 w-full" />}>
            <SalesExpensesChart months={d.lastTwelveMonths} />
          </Suspense>
        </Panel>
      </div>

      <div className="mt-6 grid gap-6 lg:grid-cols-2">
        <Panel title="Most overdue invoices"
          link={<Link to="/reports?report=receivables-aging" className="link text-sm">Aging report</Link>}>
          {d.overdueInvoices.length === 0 ? (
            <p className="mt-3 text-sm text-slate-500">Nothing is overdue.</p>
          ) : (
            <ul className="mt-3 divide-y divide-slate-100 text-sm">
              {d.overdueInvoices.map((invoice) => (
                <li key={invoice.id} className="flex items-center justify-between gap-4 py-2.5">
                  <span aria-hidden="true" className="grid size-8 shrink-0 place-items-center rounded-full bg-red-50 text-red-600">
                    <CalendarClock className="size-4" />
                  </span>
                  <span className="min-w-0 flex-1">
                    <Link to={`/invoices/${invoice.id}`} className="link font-medium">
                      {invoice.invoiceNumber}
                    </Link>{' '}
                    {invoice.customerName}
                    <span className="block text-xs text-slate-500">
                      Due {formatDate(invoice.dueDate)} · {invoice.daysOverdue} {invoice.daysOverdue === 1 ? 'day' : 'days'} late
                    </span>
                  </span>
                  <span className="font-medium text-slate-900 tabular-nums">{formatRupees(invoice.balanceDue)}</span>
                </li>
              ))}
            </ul>
          )}
        </Panel>

        <Panel title="Recent payments"
          link={<Link to="/payments" className="link text-sm">All payments</Link>}>
          {d.recentPayments.length === 0 ? (
            <p className="mt-3 text-sm text-slate-500">No payments yet.</p>
          ) : (
            <ul className="mt-3 divide-y divide-slate-100 text-sm">
              {d.recentPayments.map((payment) => (
                <li key={payment.id} className="flex items-center justify-between gap-4 py-2.5">
                  <span aria-hidden="true" className="grid size-8 shrink-0 place-items-center rounded-full bg-emerald-50 text-emerald-700">
                    <ArrowDownLeft className="size-4" />
                  </span>
                  <span className="min-w-0 flex-1">
                    <Link to={`/payments/${payment.id}`} className="link font-medium">
                      {payment.customerName}
                    </Link>
                    <span className="block text-xs text-slate-500">{formatDate(payment.paymentDate)}</span>
                  </span>
                  <span className="font-medium text-emerald-700 tabular-nums">+{formatRupees(payment.amount)}</span>
                </li>
              ))}
            </ul>
          )}
        </Panel>
      </div>
    </div>
  )
}
