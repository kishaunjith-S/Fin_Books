/**
 * Error alerts (Sentry, ADR 018), only where the build was given a DSN (VITE_SENTRY_DSN, set from
 * SENTRY_DSN when the live site's image is built). Elsewhere, locally and in tests, nothing is
 * loaded or sent.
 *
 * The SDK is a separate file fetched after the page has started, so it never slows the first
 * paint. Once running it reports uncaught errors: React 19 passes an error no component handled
 * to window.reportError, which Sentry listens for. Only errors: no performance tracing, no session
 * replay, and no personal data (sendDefaultPii false: no IP address or cookies).
 */
export function startMonitoring(dsn = import.meta.env.VITE_SENTRY_DSN, load = () => import('./sentry')) {
  if (!dsn) return Promise.resolve(false)
  return load()
    .then((Sentry) => {
      Sentry.init({
        dsn,
        environment: import.meta.env.MODE === 'production' ? 'production' : 'development',
        sendDefaultPii: false,
        tracesSampleRate: 0,
      })
      return true
    })
    // Monitoring must never break the app: if the file cannot load (offline, blocked), go on without it.
    .catch(() => false)
}
