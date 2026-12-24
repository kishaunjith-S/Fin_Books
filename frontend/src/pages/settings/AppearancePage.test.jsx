import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it } from 'vitest'
import ThemeProvider from '../../theme/ThemeProvider'
import { STORAGE_KEY } from '../../theme/themeOptions'
import AppearancePage from './AppearancePage'

const renderPage = () => render(<ThemeProvider><AppearancePage /></ThemeProvider>)
const root = document.documentElement

describe('AppearancePage', () => {
  beforeEach(() => window.localStorage.clear())

  it('applies a choice at once and remembers it in this browser', async () => {
    renderPage()
    await userEvent.click(within(screen.getByRole('group', { name: 'Theme' })).getByRole('radio', { name: 'Dark' }))
    await userEvent.click(screen.getByRole('radio', { name: 'Teal' }))
    await userEvent.click(screen.getByRole('radio', { name: 'Compact' }))

    expect(root.dataset).toMatchObject({ theme: 'dark', accent: 'teal', density: 'compact' })
    expect(JSON.parse(window.localStorage.getItem(STORAGE_KEY))).toMatchObject({ mode: 'dark', accent: 'teal', density: 'compact' })
  })

  it('resets to the defaults', async () => {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify({ mode: 'dark', accent: 'rose' }))
    renderPage()
    expect(screen.getByRole('radio', { name: 'Rose' })).toBeChecked()

    await userEvent.click(screen.getByRole('button', { name: /reset to defaults/i }))
    expect(screen.getByRole('radio', { name: 'Blue' })).toBeChecked()
    expect(screen.getByRole('radio', { name: 'Match my device' })).toBeChecked()
    expect(screen.getByRole('button', { name: /reset to defaults/i })).toBeDisabled()
  })
})
