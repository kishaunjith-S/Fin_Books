import { useCallback, useEffect, useMemo, useState } from 'react'
import * as authApi from '../api/auth'
import { setSessionEndedHandler } from '../api/client'
import { AuthContext } from './authContext'

/** Holds the login state for the whole app (see useAuth in authContext.js). */
export default function AuthProvider({ children }) {
  const [state, setState] = useState({ status: 'loading', user: null })

  const signIn = useCallback((data) => setState({ status: 'signedIn', user: data.user }), [])
  const signOutLocally = useCallback(() => setState({ status: 'signedOut', user: null }), [])

  // On page load the token in memory is gone; the refresh cookie (if any) gets a new one.
  useEffect(() => {
    let active = true
    authApi
      .refresh()
      .then((data) => active && signIn(data))
      .catch(() => active && signOutLocally())
    setSessionEndedHandler(signOutLocally)
    return () => {
      active = false
    }
  }, [signIn, signOutLocally])

  const value = useMemo(
    () => ({
      ...state,
      login: async (email, password) => signIn(await authApi.login(email, password)),
      signup: async (values) => signIn(await authApi.signup(values)),
      acceptInvitation: async (token, values) => signIn(await authApi.acceptInvitation(token, values)),
      switchOrganization: async (organizationId) => signIn(await authApi.switchOrganization(organizationId)),
      logout: async () => {
        try {
          await authApi.logout()
        } finally {
          signOutLocally()
        }
      },
    }),
    [state, signIn, signOutLocally],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

