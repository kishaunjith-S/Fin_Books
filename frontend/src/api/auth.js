import apiClient, { refreshSession, setAccessToken } from './client'

// Each returns the reply body: { accessToken, tokenType, expiresIn, user }.
// The refresh token arrives as an httpOnly cookie, which only the browser handles.

export async function signup(values) {
  const { data } = await apiClient.post('/auth/signup', values)
  setAccessToken(data.accessToken)
  return data
}

export async function login(email, password) {
  const { data } = await apiClient.post('/auth/login', { email, password })
  setAccessToken(data.accessToken)
  return data
}

export const refresh = refreshSession

export async function logout() {
  try {
    await apiClient.post('/auth/logout')
  } finally {
    // Forget the token even if the server could not be reached.
    setAccessToken(null)
  }
}

/** Public: what an invitation link is for, before joining. */
export async function getInvitation(token) {
  const { data } = await apiClient.get(`/auth/invitations/${encodeURIComponent(token)}`)
  return data
}

/** Joins through an invitation link and logs in to that organization. */
export async function acceptInvitation(token, { fullName, password }) {
  const { data } = await apiClient.post(`/auth/invitations/${encodeURIComponent(token)}/accept`, {
    fullName,
    password,
  })
  setAccessToken(data.accessToken)
  return data
}

export async function listMyOrganizations() {
  const { data } = await apiClient.get('/auth/organizations')
  return data
}

export async function switchOrganization(organizationId) {
  const { data } = await apiClient.post('/auth/switch-organization', { organizationId })
  setAccessToken(data.accessToken)
  return data
}
