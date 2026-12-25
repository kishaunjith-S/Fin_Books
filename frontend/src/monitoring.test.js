import { describe, expect, it, vi } from 'vitest'
import { startMonitoring } from './monitoring'

describe('startMonitoring', () => {
  it('loads nothing without a DSN', async () => {
    const load = vi.fn()
    expect(await startMonitoring('', load)).toBe(false)
    expect(load).not.toHaveBeenCalled()
  })

  it('starts Sentry for errors only, without personal data', async () => {
    const init = vi.fn()
    expect(await startMonitoring('https://key@o1.ingest.sentry.io/2', async () => ({ init }))).toBe(true)
    expect(init).toHaveBeenCalledWith(expect.objectContaining({
      dsn: 'https://key@o1.ingest.sentry.io/2', sendDefaultPii: false, tracesSampleRate: 0,
    }))
  })

  it('keeps the app running when the SDK cannot load', async () => {
    expect(await startMonitoring('https://key@o1.ingest.sentry.io/2', () => Promise.reject(new Error('offline')))).toBe(false)
  })
})
