import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import * as authApi from '../api/auth'
import { useAuth } from './authContext'
import AuthProvider from './AuthProvider'

vi.mock('../api/auth', () => ({ refresh: vi.fn(), login: vi.fn(), signup: vi.fn(), logout: vi.fn() }))

function Status() {
  const { status, user, logout } = useAuth()
  return (
    <>
      <p>{status === 'signedIn' ? `Hello ${user.fullName}` : status}</p>
      <button type="button" onClick={logout}>Log out</button>
    </>
  )
}

const asha = { accessToken: 't', user: { fullName: 'Asha Rao', organizationName: 'Rao Traders' } }

describe('AuthProvider', () => {
  it('stays logged in across a page reload by using the refresh cookie', async () => {
    authApi.refresh.mockResolvedValue(asha)
    render(<AuthProvider><Status /></AuthProvider>)

    expect(screen.getByText('loading')).toBeInTheDocument()
    expect(await screen.findByText('Hello Asha Rao')).toBeInTheDocument()
  })

  it('is signed out when there is no valid refresh cookie, and after logging out', async () => {
    const user = userEvent.setup()
    authApi.refresh.mockRejectedValueOnce({ response: { status: 401 } })
    render(<AuthProvider><Status /></AuthProvider>)
    expect(await screen.findByText('signedOut')).toBeInTheDocument()

    authApi.logout.mockResolvedValue()
    await user.click(screen.getByRole('button', { name: 'Log out' }))
    expect(authApi.logout).toHaveBeenCalledOnce()
    expect(screen.getByText('signedOut')).toBeInTheDocument()
  })
})
