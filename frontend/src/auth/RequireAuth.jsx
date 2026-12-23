import { Navigate, Outlet, useLocation } from 'react-router'
import { useAuth } from './authContext'

/**
 * Wraps the routes that need a login. Signed out: go to /login, remembering where the user
 * was heading so they land back there afterwards. This only decides what to show; the
 * backend still checks the token on every request, which is what actually protects the data.
 */
export default function RequireAuth() {
  const { status } = useAuth()
  const location = useLocation()

  if (status === 'loading') {
    return <p className="p-6 text-sm text-slate-500">Loading…</p>
  }
  if (status === 'signedOut') {
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
  }
  return <Outlet />
}
