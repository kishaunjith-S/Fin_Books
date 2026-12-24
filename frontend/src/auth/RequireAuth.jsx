import { Navigate, Outlet, useLocation } from 'react-router'
import { useAuth } from './authContext'
import Logo from '../components/layout/Logo'

/**
 * Wraps the routes that need a login. Signed out: go to /login, remembering where the user
 * was heading so they land back there afterwards. This only decides what to show; the
 * backend still checks the token on every request, which is what actually protects the data.
 */
export default function RequireAuth() {
  const { status } = useAuth()
  const location = useLocation()

  if (status === 'loading') {
    return (
      <div role="status" className="grid min-h-screen place-items-center bg-slate-50" style={{ '--sidebar-brand': 'var(--color-slate-900)' }}>
        <div className="flex flex-col items-center gap-4 animate-fade-in">
          <div className="animate-pulse"><Logo /></div>
          <p className="text-sm text-slate-500">Loading…</p>
        </div>
      </div>
    )
  }
  if (status === 'signedOut') {
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
  }
  return <Outlet />
}
