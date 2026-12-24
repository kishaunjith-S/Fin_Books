import { createContext, useContext } from 'react'

export const ThemeContext = createContext(null)

/** The current appearance, what it resolves to, and setAppearance({ ...changes }). */
export function useTheme() {
  const value = useContext(ThemeContext)
  if (!value) throw new Error('useTheme must be used inside <ThemeProvider>')
  return value
}
