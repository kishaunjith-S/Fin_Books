import {
  BarChart3, BookOpen, ChevronsLeft, ChevronsRight, FileText, History, LayoutDashboard, NotebookPen,
  Package, Palette, Receipt, Truck, Users, UsersRound, Wallet,
} from 'lucide-react'
import { NavLink } from 'react-router'
import { usePermissions } from '../../auth/authContext'
import Logo from './Logo'

// Sidebar entries, grouped the way an accountant thinks about the work.
const NAV_GROUPS = [
  { items: [{ to: '/', label: 'Dashboard', icon: LayoutDashboard }] },
  {
    title: 'Sales',
    items: [
      { to: '/customers', label: 'Customers', icon: Users },
      { to: '/items', label: 'Items', icon: Package },
      { to: '/invoices', label: 'Invoices', icon: FileText },
      { to: '/payments', label: 'Payments received', icon: Wallet },
    ],
  },
  {
    title: 'Purchases',
    items: [
      { to: '/vendors', label: 'Vendors', icon: Truck },
      { to: '/expenses', label: 'Expenses', icon: Receipt },
    ],
  },
  {
    title: 'Accountant',
    items: [
      { to: '/accounts', label: 'Chart of accounts', icon: BookOpen },
      { to: '/journals', label: 'Manual journals', icon: NotebookPen },
      { to: '/reports', label: 'Reports', icon: BarChart3 },
    ],
  },
  {
    title: 'Organization',
    items: [
      { to: '/team', label: 'Team', icon: UsersRound },
      // Only admins may read the audit log, so only they see the entry.
      { to: '/activity', label: 'Activity', icon: History, adminOnly: true },
      { to: '/settings/appearance', label: 'Appearance', icon: Palette },
    ],
  },
]

// NavLink is a <Link> that knows whether its URL is the current one, so the active entry
// is highlighted. Colours come from the --sidebar-* variables (dark or light sidebar, index.css).
function navClass(collapsed) {
  return ({ isActive }) => [
    'group relative flex items-center gap-3 rounded-lg py-2 text-sm font-medium transition-colors duration-150',
    collapsed ? 'justify-center px-2' : 'px-3',
    isActive
      ? 'bg-[var(--sidebar-active-bg)] text-[var(--sidebar-active-text)]'
      : 'text-[var(--sidebar-text)] hover:bg-[var(--sidebar-hover)] hover:text-[var(--sidebar-active-text)]',
  ].join(' ')
}

/**
 * The main menu. On a desktop it sits on the left (collapsible to icons); on a phone the same
 * menu opens in a drawer (`drawer`), full width, where picking a page calls `onNavigate`.
 */
export default function Sidebar({ collapsed = false, onToggle, drawer = false, onNavigate }) {
  const { isAdmin } = usePermissions()
  const groups = NAV_GROUPS
    .map((group) => ({ ...group, items: group.items.filter((item) => isAdmin || !item.adminOnly) }))
    .filter((group) => group.items.length > 0)

  return (
    <aside
      className={`flex shrink-0 flex-col border-r border-[var(--sidebar-border)] bg-[var(--sidebar-bg)]
        ${drawer ? 'h-full w-72' : `sticky top-0 h-screen transition-[width] duration-200 ease-out ${collapsed ? 'w-16' : 'w-60'}`}`}
    >
      <div className={`flex h-14 items-center ${collapsed ? 'justify-center' : 'px-5'}`}>
        <Logo compact={collapsed} />
      </div>

      <nav aria-label="Main" className="flex-1 space-y-5 overflow-y-auto px-3 py-3 [scrollbar-width:thin]">
        {groups.map((group, index) => (
          <div key={group.title ?? index}>
            {group.title && !collapsed && (
              <div className="mb-1 px-3 text-[11px] font-semibold uppercase tracking-wider text-[var(--sidebar-muted)]">
                {group.title}
              </div>
            )}
            <div className="space-y-0.5">
              {group.items.map(({ to, label, icon: Icon }) => (
                // "end" on "/" stops Dashboard from being highlighted on every page.
                <NavLink key={to} to={to} end={to === '/'} className={navClass(collapsed)} title={collapsed ? label : undefined}
                  onClick={onNavigate}>
                  {({ isActive }) => (
                    <>
                      {isActive && <span aria-hidden="true" className="absolute inset-y-1.5 left-0 w-1 rounded-r bg-brand-500" />}
                      <Icon aria-hidden="true" className="size-[18px] shrink-0 opacity-90" strokeWidth={1.9} />
                      <span className={collapsed ? 'sr-only' : 'truncate'}>{label}</span>
                    </>
                  )}
                </NavLink>
              ))}
            </div>
          </div>
        ))}
      </nav>

      {onToggle && (
        <div className="border-t border-[var(--sidebar-border)] p-3">
          <button
            type="button"
            onClick={onToggle}
            aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            className={`flex w-full items-center gap-3 rounded-lg py-2 text-sm text-[var(--sidebar-muted)] transition-colors
              hover:bg-[var(--sidebar-hover)] hover:text-[var(--sidebar-active-text)] ${collapsed ? 'justify-center px-2' : 'px-3'}`}
          >
            {collapsed ? <ChevronsRight aria-hidden="true" className="size-[18px]" />
              : <><ChevronsLeft aria-hidden="true" className="size-[18px]" /><span>Collapse</span></>}
          </button>
        </div>
      )}
    </aside>
  )
}
