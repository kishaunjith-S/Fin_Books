// Runs before every test file.
import '@testing-library/jest-dom/vitest' // adds matchers like toBeInTheDocument()
import { cleanup } from '@testing-library/react'
import { afterEach, vi } from 'vitest'

// Remove what the previous test rendered, and reset every mock between tests.
afterEach(() => {
  cleanup()
  vi.clearAllMocks()
})
