import { NavLink } from 'react-router'
import { usePermissions } from '../../auth/authContext'

// Sidebar entries.
const NAV_ITEMS = [
  { to: '/', label: 'Dashboard' },
  { to: '/customers', label: 'Customers' },
  { to: '/vendors', label: 'Vendors' },
  { to: '/items', label: 'Items' },
  { to: '/invoices', label: 'Invoices' },
  { to: '/payments', label: 'Payments received' },
  { to: '/expenses', label: 'Expenses' },
  { to: '/accounts', label: 'Chart of accounts' },
  { to: '/journals', label: 'Manual journals' },
  { to: '/reports', label: 'Reports' },
  { to: '/team', label: 'Team' },
  // Only admins may read the audit log, so only they see the entry.
  { to: '/activity', label: 'Activity', adminOnly: true },
]

// NavLink is a <Link> that knows whether its URL is the current one,
// so the active entry can be highlighted.
function navClass({ isActive }) {
  const base = 'block rounded-md px-3 py-2 text-sm font-medium'
  return isActive
    ? `${base} bg-brand-600 text-white`
    : `${base} text-slate-300 hover:bg-slate-800 hover:text-white`
}

export default function Sidebar() {
  const { isAdmin } = usePermissions()
  const items = NAV_ITEMS.filter((item) => isAdmin || !item.adminOnly)
  return (
    <aside className="w-56 shrink-0 bg-slate-900 px-3 py-4">
      <div className="mb-6 px-3 text-lg font-semibold text-white">Fin_Books</div>

      <nav className="space-y-1">
        {items.map((item) => (
          // "end" on "/" stops Dashboard from being highlighted on every page.
          <NavLink key={item.to} to={item.to} end={item.to === '/'} className={navClass}>
            {item.label}
          </NavLink>
        ))}
      </nav>
    </aside>
  )
}
