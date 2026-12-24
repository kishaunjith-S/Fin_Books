import { BookOpenCheck, FileText, ShieldCheck, Users } from 'lucide-react'
import Logo from '../../components/layout/Logo'

const POINTS = [
  { icon: FileText, title: 'GST-ready invoices', text: 'CGST, SGST or IGST worked out for you, with PDF invoices.' },
  { icon: BookOpenCheck, title: 'Books that balance', text: 'Every invoice, payment and expense posts a double-entry journal.' },
  { icon: Users, title: 'Built for your team', text: 'Invite your accountant, set roles, and see who changed what.' },
  { icon: ShieldCheck, title: 'Private by design', text: 'Each organization’s data is walled off on every request.' },
]

/** The page around the login, sign-up and invitation forms: the product on the left, the form on the right. */
export default function AuthCard({ title, children, footer }) {
  return (
    <div className="flex min-h-screen bg-slate-50 text-slate-800">
      <aside className="relative hidden w-[44%] max-w-xl flex-col justify-between overflow-hidden bg-gradient-to-br from-brand-700 via-brand-800 to-slate-950 p-10 text-white lg:flex"
        style={{ '--sidebar-brand': '#ffffff' }}>
        <div aria-hidden="true" className="pointer-events-none absolute -right-24 -top-24 size-96 rounded-full bg-white/10 blur-3xl" />
        <div aria-hidden="true" className="pointer-events-none absolute -bottom-32 -left-16 size-96 rounded-full bg-brand-400/20 blur-3xl" />
        <Logo />
        <div className="relative">
          <h2 className="text-3xl font-semibold leading-tight tracking-tight">Accounting that keeps up with your business.</h2>
          <p className="mt-3 max-w-md text-white/75">Invoices, payments, expenses and real double-entry books for Indian small businesses.</p>
          <ul className="mt-8 space-y-5">
            {POINTS.map(({ icon: Icon, title: heading, text }) => (
              <li key={heading} className="flex gap-3.5">
                <span aria-hidden="true" className="grid size-9 shrink-0 place-items-center rounded-lg bg-white/10 ring-1 ring-white/15">
                  <Icon className="size-[18px]" />
                </span>
                <span><span className="block font-medium">{heading}</span><span className="text-sm text-white/70">{text}</span></span>
              </li>
            ))}
          </ul>
        </div>
        <p className="relative text-xs text-white/50">A portfolio project. Keep nothing in the demo you cannot lose.</p>
      </aside>

      <main className="flex flex-1 items-center justify-center px-4 py-10">
        <div className="w-full max-w-md animate-fade-in">
          <div className="mb-8 lg:hidden" style={{ '--sidebar-brand': 'var(--color-slate-900)' }}><Logo /></div>
          <div className="card p-8 shadow-lg">
            <h1 className="text-xl font-semibold tracking-tight text-slate-900">{title}</h1>
            <div className="mt-5">{children}</div>
          </div>
          {footer && <p className="mt-5 text-center text-sm text-slate-600">{footer}</p>}
        </div>
      </main>
    </div>
  )
}
