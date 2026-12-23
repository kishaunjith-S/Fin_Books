import { createContext, useContext } from 'react'

// Who is logged in, shared with every component through React context (like a global,
// but scoped to the component tree, and components using it re-render when it changes).
// Filled in by <AuthProvider>.
export const AuthContext = createContext(null)

/**
 * { status, user, login, signup, logout, acceptInvitation, switchOrganization }
 * status: "loading" (checking the refresh cookie), "signedIn" or "signedOut".
 * user: { userId, email, fullName, organizationId, organizationName, role } when signed in.
 */
export function useAuth() {
  const auth = useContext(AuthContext)
  if (!auth) throw new Error('useAuth must be used inside <AuthProvider>')
  return auth
}

/**
 * What the logged-in user's role lets them do, for showing or hiding buttons. Only a
 * convenience: the backend checks every request and refuses with 403 whatever the screen shows.
 * Outside an <AuthProvider> (component tests) everything is shown.
 */
export function usePermissions() {
  const role = useContext(AuthContext)?.user?.role ?? 'ADMIN'
  return { canEdit: role !== 'VIEWER', isAdmin: role === 'ADMIN' }
}
