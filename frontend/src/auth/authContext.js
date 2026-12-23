import { createContext, useContext } from 'react'

// Who is logged in, shared with every component through React context (like a global,
// but scoped to the component tree, and components using it re-render when it changes).
// Filled in by <AuthProvider>.
export const AuthContext = createContext(null)

/**
 * { status, user, login, signup, logout }
 * status: "loading" (checking the refresh cookie), "signedIn" or "signedOut".
 * user: { userId, email, fullName, organizationId, organizationName, role } when signed in.
 */
export function useAuth() {
  const auth = useContext(AuthContext)
  if (!auth) throw new Error('useAuth must be used inside <AuthProvider>')
  return auth
}
