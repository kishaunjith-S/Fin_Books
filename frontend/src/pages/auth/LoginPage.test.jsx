import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { AuthContext } from '../../auth/authContext'
import RequireAuth from '../../auth/RequireAuth'
import LocationProbe from '../../test/LocationProbe'
import LoginPage from './LoginPage'

/** The app's routes with a fake login state, starting at `url`. */
function renderApp(url, auth) {
  const value = { status: 'signedOut', user: null, login: vi.fn(), signup: vi.fn(), logout: vi.fn(), ...auth }
  render(
    <AuthContext.Provider value={value}>
      <MemoryRouter initialEntries={[url]}>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route element={<RequireAuth />}>
            <Route path="/invoices" element={<p>Invoices page</p>} />
          </Route>
        </Routes>
        <LocationProbe />
      </MemoryRouter>
    </AuthContext.Provider>,
  )
  return value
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
