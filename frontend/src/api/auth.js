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
