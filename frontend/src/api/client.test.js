import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import apiClient, { setAccessToken, setSessionEndedHandler } from './client'

// Replaces the network: every request goes to this fake "server" instead.
// It answers 401 to any token except "fresh", and /auth/refresh with a new token.
let adapter
let refreshCalls

function reply(config, status, data) {
  const response = { status, data, headers: {}, config, statusText: String(status) }
  if (status >= 400) {
    const error = new Error(`Request failed with status ${status}`)
    error.config = config
    error.response = response
    return Promise.reject(error)
  }
  return Promise.resolve(response)
}

beforeEach(() => {
  refreshCalls = 0
  adapter = vi.fn(async (config) => {
    if (config.url === '/auth/refresh') {
      refreshCalls++
      await new Promise((resolve) => setTimeout(resolve, 5)) // a real refresh takes a moment
      return reply(config, 200, { accessToken: 'fresh' })
    }
    return config.headers.Authorization === 'Bearer fresh'
      ? reply(config, 200, { url: config.url })
      : reply(config, 401, { title: 'Unauthorized' })
  })
  apiClient.defaults.adapter = adapter
  setAccessToken('expired')
})

afterEach(() => {
  setAccessToken(null)
  setSessionEndedHandler(() => {})
})

describe('apiClient', () => {
  it('sends the access token on every request', async () => {
    setAccessToken('fresh')
    await apiClient.get('/customers')
    expect(adapter.mock.calls[0][0].headers.Authorization).toBe('Bearer fresh')
  })

  it('on a 401 refreshes once and repeats the request with the new token', async () => {
    const { data } = await apiClient.get('/customers')

    expect(data).toEqual({ url: '/customers' })
    expect(refreshCalls).toBe(1)
    expect(adapter).toHaveBeenCalledTimes(3) // first try, refresh, retry
  })

  it('shares one refresh between requests that fail at the same time', async () => {
    // Two refreshes with the same cookie would look like a stolen token to the backend.
    const results = await Promise.all([apiClient.get('/customers'), apiClient.get('/invoices')])

    expect(results.map((r) => r.data.url)).toEqual(['/customers', '/invoices'])
    expect(refreshCalls).toBe(1)
  })

  it('ends the session when the refresh fails too', async () => {
    const ended = vi.fn()
    setSessionEndedHandler(ended)
    adapter.mockImplementation((config) => reply(config, 401, {}))

    await expect(apiClient.get('/customers')).rejects.toMatchObject({ response: { status: 401 } })
    expect(ended).toHaveBeenCalledOnce()
    expect(adapter).toHaveBeenCalledTimes(2) // first try, refresh; no endless loop
  })

  it('does not refresh for a failed login: the 401 goes straight to the form', async () => {
    await expect(apiClient.post('/auth/login', {})).rejects.toMatchObject({ response: { status: 401 } })
    expect(refreshCalls).toBe(0)
  })
})
