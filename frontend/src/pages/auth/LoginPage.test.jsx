import { render, screen } from '@testing-library/react'
import { useState } from 'react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { AuthContext } from '../../auth/authContext'
import RequireAuth from '../../auth/RequireAuth'
import LocationProbe from '../../test/LocationProbe'
import LoginPage from './LoginPage'

/**
 * The app's routes with a fake login state, starting at `url`. Like the real AuthProvider,
 * a successful login() switches the state to signed in (otherwise RequireAuth would send
 * the user straight back to /login).
 */
function renderApp(url, auth) {
  const calls = { login: auth.login ?? vi.fn().mockResolvedValue() }
  function FakeAuth({ children }) {
    const [status, setStatus] = useState(auth.status ?? 'signedOut')
    const value = {
      status,
      user: status === 'signedIn' ? { fullName: 'Asha Rao' } : null,
      signup: vi.fn(),
      logout: vi.fn(),
      login: async (...args) => {
        await calls.login(...args)
        setStatus('signedIn')
      },
    }
    return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
  }
  render(
    <FakeAuth>
      <MemoryRouter initialEntries={[url]}>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route element={<RequireAuth />}>
            <Route path="/invoices" element={<p>Invoices page</p>} />
          </Route>
        </Routes>
        <LocationProbe />
      </MemoryRouter>
    </FakeAuth>,
  )
  return calls
}

const location = () => screen.getByTestId('location').textContent.split('|')[0]

describe('login', () => {
  it('sends a signed-out visitor to the login page, then back where they were going', async () => {
    const user = userEvent.setup()
    const auth = renderApp('/invoices?status=PAID', {})
    expect(location()).toBe('/login')

    await user.type(screen.getByLabelText('Email'), 'asha@example.com')
    await user.type(screen.getByLabelText('Password'), 'correct horse battery')
    await user.click(screen.getByRole('button', { name: 'Log in' }))

    expect(auth.login).toHaveBeenCalledWith('asha@example.com', 'correct horse battery')
    expect(await screen.findByText('Invoices page')).toBeInTheDocument()
    expect(location()).toBe('/invoices?status=PAID')
  })

  it('shows the server message and clears the password when login fails', async () => {
    const user = userEvent.setup()
    const login = vi.fn().mockRejectedValue({
      response: { status: 401, data: { detail: 'Email or password is incorrect' } },
    })
    renderApp('/login', { login })

    await user.type(screen.getByLabelText('Email'), 'asha@example.com')
    await user.type(screen.getByLabelText('Password'), 'wrong password')
    await user.click(screen.getByRole('button', { name: 'Log in' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Email or password is incorrect')
    expect(screen.getByLabelText('Password')).toHaveValue('')
    expect(location()).toBe('/login')
  })

  it('checks for empty fields before calling the server', async () => {
    const user = userEvent.setup()
    const auth = renderApp('/login', {})

    await user.click(screen.getByRole('button', { name: 'Log in' }))

    expect(screen.getAllByText('must not be blank')).toHaveLength(2)
    expect(auth.login).not.toHaveBeenCalled()
  })

  it('shows the page while signed in', () => {
    renderApp('/invoices', { status: 'signedIn', user: { fullName: 'Asha Rao' } })
    expect(screen.getByText('Invoices page')).toBeInTheDocument()
  })

  it('waits for the session check before deciding', () => {
    renderApp('/invoices', { status: 'loading' })
    expect(screen.getByText('Loading…')).toBeInTheDocument()
    expect(location()).toBe('/invoices')
  })
})
