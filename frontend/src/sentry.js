// Only what monitoring.js uses. Importing a named export (not the whole package) lets the build
// leave out the parts of the SDK this app never turns on (session replay, feedback widget ...).
export { init } from '@sentry/react'
