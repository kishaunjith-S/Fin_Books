import { ChevronDown, FileText, LogOut, Menu as MenuIcon, Moon, NotebookPen, Package, Palette, Plus, Receipt, Sun, Users, Wallet } from 'lucide-react'
import { Link, useNavigate } from 'react-router'
import { useAuth, usePermissions } from '../../auth/authContext'
import { roleLabel } from '../../constants/roles'
import { useTheme } from '../../theme/themeContext'
import Menu, { menuItemClass } from '../Menu'
import OrganizationSwitcher from './OrganizationSwitcher'

const QUICK_CREATE = [
  { to: '/invoices/new', label: 'Invoice', icon: FileText },
  { to: '/payments/new', label: 'Payment received', icon: Wallet },
  { to: '/customers/new', label: 'Customer', icon: Users },
  { to: '/items/new', label: 'Item', icon: Package },
  { to: '/expenses/new', label: 'Expense', icon: Receipt },
  { to: '/journals/new', label: 'Manual journal', icon: NotebookPen },
]

function initials(name = '') {
  return name.split(/\s+/).filter(Boolean).slice(0, 2).map((part) => part[0].toUpperCase()).join('') || '?'
}

/** The bar above every page: organization, quick create, light/dark switch and the user's menu. */
export default function TopBar({ onOpenMenu }) {
  const { user, logout } = useAuth()
  const { canEdit } = usePermissions()
  const { resolvedMode, setAppearance } = useTheme()
  const navigate = useNavigate()
  const dark = resolvedMode === 'dark'

  async function logOut() {
    await logout()
    navigate('/login', { replace: true })
  }

  return (
    <header className="sticky top-0 z-20 flex h-14 items-center justify-between gap-2 border-b sm:gap-4 border-slate-200 bg-surface/85 px-4 sm:px-6 backdrop-blur print:hidden">
      <div className="flex min-w-0 items-center gap-2">
        {onOpenMenu && (
          <button type="button" onClick={onOpenMenu} aria-label="Open menu" className="btn btn-ghost -ml-2 size-9 shrink-0 p-0">
            <MenuIcon aria-hidden="true" className="size-5" />
          </button>
        )}
        <OrganizationSwitcher />
      </div>

      <div className="flex items-center gap-2">
        {canEdit && (
          <Menu label="Quick create" buttonClassName="btn btn-primary btn-sm"
            button={<><Plus aria-hidden="true" className="size-4" /> <span className="max-sm:sr-only">New</span>
              <ChevronDown aria-hidden="true" className="size-3.5 opacity-80 max-sm:hidden" /></>}>
            {(close) => (
              <>
                <div className="px-2.5 pb-1 pt-1.5 text-xs font-medium text-slate-500">Create</div>
                {QUICK_CREATE.map(({ to, label, icon: Icon }) => (
                  <Link key={to} to={to} onClick={close} className={menuItemClass}>
                    <Icon aria-hidden="true" className="size-4 text-slate-500" /> {label}
                  </Link>
                ))}
              </>
            )}
          </Menu>
        )}

        <button type="button" onClick={() => setAppearance({ mode: dark ? 'light' : 'dark' })}
          aria-label={dark ? 'Switch to light mode' : 'Switch to dark mode'} title={dark ? 'Light mode' : 'Dark mode'}
          className="btn btn-ghost size-9 p-0">
          {dark ? <Sun aria-hidden="true" className="size-[18px]" /> : <Moon aria-hidden="true" className="size-[18px]" />}
        </button>

        <Menu label="Account" buttonClassName="flex items-center gap-2 rounded-full p-0.5 pr-2 transition-colors hover:bg-slate-100"
          button={
            <>
              <span aria-hidden="true" className="grid size-8 place-items-center rounded-full bg-brand-100 text-xs font-semibold text-link">
                {initials(user.fullName)}
              </span>
              <span className="hidden text-left leading-tight sm:block">
                <span className="block text-sm font-medium text-slate-800">{user.fullName}</span>
                <span className="block text-xs text-slate-500">{roleLabel(user.role)}</span>
              </span>
              <ChevronDown aria-hidden="true" className="size-3.5 text-slate-400" />
            </>
          }>
          {(close) => (
            <>
              <div className="border-b border-slate-100 px-2.5 pb-2 pt-1.5">
                <div className="text-sm font-medium text-slate-900">{user.fullName}</div>
                <div className="truncate text-xs text-slate-500">{user.email}</div>
              </div>
              <div className="pt-1">
                <Link to="/settings/appearance" onClick={close} className={menuItemClass}>
                  <Palette aria-hidden="true" className="size-4 text-slate-500" /> Appearance
                </Link>
                <button type="button" onClick={() => { close(); logOut() }} className={menuItemClass}>
                  <LogOut aria-hidden="true" className="size-4 text-slate-500" /> Log out
                </button>
              </div>
            </>
          )}
        </Menu>
      </div>
    </header>
  )
}
