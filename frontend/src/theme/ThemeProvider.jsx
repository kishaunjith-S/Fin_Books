import { useCallback, useEffect, useMemo, useState } from 'react'
import { ThemeContext } from './themeContext'
import { applyAppearance, readAppearance, resolveMode, STORAGE_KEY } from './themeOptions'

const darkQuery = () => window.matchMedia?.('(prefers-color-scheme: dark)')

/** Holds the Appearance choices, saves them, and keeps <html> in step (also when the device's mode changes). */
export default function ThemeProvider({ children }) {
  const [appearance, setState] = useState(() => readAppearance())
  const [prefersDark, setPrefersDark] = useState(() => darkQuery()?.matches ?? false)

  useEffect(() => {
    const query = darkQuery()
    if (!query) return undefined
    const onChange = (event) => setPrefersDark(event.matches)
    query.addEventListener('change', onChange)
    return () => query.removeEventListener('change', onChange)
  }, [])

  useEffect(() => {
    applyAppearance(appearance, prefersDark)
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(appearance))
  }, [appearance, prefersDark])

  const setAppearance = useCallback((changes) => setState((current) => ({ ...current, ...changes })), [])

  const value = useMemo(
    () => ({ appearance, setAppearance, resolvedMode: resolveMode(appearance.mode, prefersDark) }),
    [appearance, setAppearance, prefersDark],
  )
  return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>
}
