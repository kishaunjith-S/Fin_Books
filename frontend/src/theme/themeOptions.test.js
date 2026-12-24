import { describe, expect, it } from 'vitest'
import { applyAppearance, DEFAULTS, readAppearance, resolveMode, STORAGE_KEY } from './themeOptions'

const storageWith = (value) => ({ getItem: (key) => (key === STORAGE_KEY ? value : null) })

describe('readAppearance', () => {
  it('gives the defaults when nothing is saved', () => {
    expect(readAppearance(storageWith(null))).toEqual(DEFAULTS)
  })

  it('keeps saved choices it knows and replaces unknown ones with the default', () => {
    const saved = JSON.stringify({ mode: 'dark', accent: 'purple-ish', density: 'compact', sidebar: 'light', collapsed: true })
    expect(readAppearance(storageWith(saved))).toEqual({ mode: 'dark', accent: 'blue', density: 'compact', sidebar: 'light', collapsed: true })
  })

  it('survives a broken saved value', () => {
    expect(readAppearance(storageWith('{not json'))).toEqual(DEFAULTS)
  })
})

describe('resolveMode', () => {
  it('follows the device only for "Match my device"', () => {
    expect(resolveMode('system', true)).toBe('dark')
    expect(resolveMode('system', false)).toBe('light')
    expect(resolveMode('light', true)).toBe('light')
  })
})

describe('applyAppearance', () => {
  it('writes the choices onto the root element for the CSS to read', () => {
    const root = document.createElement('html')
    applyAppearance({ ...DEFAULTS, accent: 'teal', density: 'compact' }, true, root)
    expect(root.dataset).toMatchObject({ theme: 'dark', accent: 'teal', density: 'compact', sidebar: 'dark' })
  })
})
