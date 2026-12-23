import { vi } from 'vitest'
import { AuthContext } from '../auth/authContext'

/** Wraps `ui` in a fake login state; returns the element and the value so tests can check calls. */
export function withAuth(ui, { role = 'ADMIN', ...overrides } = {}) {
  const value = {
    status: 'signedIn',
    user: { userId: 1, fullName: 'Asha Rao', email: 'asha@example.com', organizationId: 10,
      organizationName: 'Rao Traders', role },
    login: vi.fn(),
    signup: vi.fn(),
    logout: vi.fn(),
    acceptInvitation: vi.fn(),
    switchOrganization: vi.fn(),
    ...overrides,
  }
  return { element: <AuthContext.Provider value={value}>{ui}</AuthContext.Provider>, auth: value }
}
