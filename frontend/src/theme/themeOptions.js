// The choices on the Appearance page. Saved in this browser only (localStorage), so each person
// picks their own look on each device; nothing is sent to the server.
export const STORAGE_KEY = 'finbooks.appearance'

export const MODES = [
  { value: 'light', label: 'Light' },
  { value: 'dark', label: 'Dark' },
  { value: 'system', label: 'Match my device' },
]

// The swatch colour is the accent's 600 step (see index.css).
export const ACCENTS = [
  { value: 'blue', label: 'Blue', swatch: '#2563eb' },
  { value: 'indigo', label: 'Indigo', swatch: '#4f46e5' },
  { value: 'violet', label: 'Violet', swatch: '#7c3aed' },
  { value: 'teal', label: 'Teal', swatch: '#0d9488' },
  { value: 'emerald', label: 'Emerald', swatch: '#059669' },
  { value: 'rose', label: 'Rose', swatch: '#e11d48' },
]

export const DENSITIES = [
  { value: 'comfortable', label: 'Comfortable' },
  { value: 'compact', label: 'Compact' },
]

export const SIDEBARS = [
  { value: 'dark', label: 'Dark' },
  { value: 'light', label: 'Light' },
]

export const DEFAULTS = { mode: 'system', accent: 'blue', density: 'comfortable', sidebar: 'dark', collapsed: false }

const allowed = {
  mode: MODES.map((o) => o.value),
  accent: ACCENTS.map((o) => o.value),
  density: DENSITIES.map((o) => o.value),
  sidebar: SIDEBARS.map((o) => o.value),
}

/** Saved choices, with anything missing or unknown replaced by the default. */
export function readAppearance(storage = window.localStorage) {
  let saved = {}
  try {
    saved = JSON.parse(storage.getItem(STORAGE_KEY)) ?? {}
  } catch {
    saved = {}
  }
  const result = { ...DEFAULTS }
  for (const key of Object.keys(allowed)) {
    if (allowed[key].includes(saved[key])) result[key] = saved[key]
  }
  result.collapsed = saved.collapsed === true
  return result
}

/** "light" or "dark": what "Match my device" means right now. */
export function resolveMode(mode, prefersDark) {
  return mode === 'system' ? (prefersDark ? 'dark' : 'light') : mode
}

/** Puts the choices on <html>, where index.css reads them. */
export function applyAppearance(appearance, prefersDark, root = document.documentElement) {
  root.dataset.theme = resolveMode(appearance.mode, prefersDark)
  root.dataset.accent = appearance.accent
  root.dataset.density = appearance.density
  root.dataset.sidebar = appearance.sidebar
}
