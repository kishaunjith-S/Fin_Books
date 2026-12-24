// Runs before the app (see index.html) so the first paint already has the saved theme.
// A separate file, not inline, because the Content-Security-Policy allows only our own scripts.
// Keep in step with src/theme/themeOptions.js.
(function () {
  var a = {}
  try { a = JSON.parse(localStorage.getItem('finbooks.appearance')) || {} } catch (e) { a = {} }
  var dark = a.mode === 'dark' || ((a.mode === undefined || a.mode === 'system') && matchMedia('(prefers-color-scheme: dark)').matches)
  var r = document.documentElement
  r.dataset.theme = dark ? 'dark' : 'light'
  r.dataset.accent = a.accent || 'blue'
  r.dataset.density = a.density || 'comfortable'
  r.dataset.sidebar = a.sidebar || 'dark'
})()
