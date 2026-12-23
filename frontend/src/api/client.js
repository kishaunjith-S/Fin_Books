import axios from 'axios'

// One shared Axios instance for every backend call.
// baseURL is relative ("/api"), so in development the request goes to Vite,
// which proxies it to Spring Boot (see vite.config.js).
const apiClient = axios.create({
  baseURL: '/api',
  timeout: 10000,
})

// --- Access token ---------------------------------------------------------------
// Kept in memory only (a plain variable), never in localStorage: a script injected into
// the page could read localStorage, and the token would outlive the tab. Reloading the
// page loses it, which is fine: the refresh cookie gets a new one (AuthProvider does that).
let accessToken = null
let onSessionEnded = () => {}

export function setAccessToken(token) {
  accessToken = token
}

/** AuthProvider registers what to do when the session cannot be renewed (show the login page). */
export function setSessionEndedHandler(handler) {
  onSessionEnded = handler
}

// Every request carries the token, if there is one.
apiClient.interceptors.request.use((config) => {
  if (accessToken) config.headers.Authorization = `Bearer ${accessToken}`
  return config
})

// --- Refresh ---------------------------------------------------------------------
// The browser sends the httpOnly refresh cookie by itself; scripts never see it.
// Calls that arrive while a refresh is running share it: two refreshes with the same
// cookie would look like a stolen token to the backend, which then ends every session.
let refreshing = null

export function refreshSession() {
  if (!refreshing) {
    refreshing = apiClient
      .post('/auth/refresh')
      .then(({ data }) => {
        setAccessToken(data.accessToken)
        return data
      })
      .finally(() => {
        refreshing = null
      })
  }
  return refreshing
}

// A 401 usually means the 15-minute access token ran out: refresh once, then repeat the
// request. If the refresh fails too, the session is over.
apiClient.interceptors.response.use(undefined, async (error) => {
  const request = error.config
  const isAuthCall = request?.url?.startsWith('/auth/')
  if (error.response?.status !== 401 || isAuthCall || request._retried) {
    throw error
  }
  request._retried = true
  try {
    await refreshSession()
  } catch {
    setAccessToken(null)
    onSessionEnded()
    throw error
  }
  return apiClient(request)
})

export default apiClient
