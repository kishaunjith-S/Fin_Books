import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { getInvitation } from '../../api/auth'
import { withAuth } from '../../test/withAuth'
import LocationProbe from '../../test/LocationProbe'
import InvitePage from './InvitePage'

vi.mock('../../api/auth', () => ({ getInvitation: vi.fn() }))

const invitation = {
  organizationName: 'Rao Traders', email: 'ravi@example.com', role: 'ACCOUNTANT', expiresAt: '2026-12-30T00:00:00Z',
}

function renderPage(details) {
  if (details instanceof Error) getInvitation.mockRejectedValue(details)
  else getInvitation.mockResolvedValue(details)
  const { element, auth } = withAuth(
    <MemoryRouter initialEntries={['/invite/tok123']}>
      <Routes>
        <Route path="/invite/:token" element={<InvitePage />} />
        <Route path="/" element={<p>Dashboard</p>} />
      </Routes>
      <LocationProbe />
    </MemoryRouter>,
    { status: 'signedOut', user: null },
  )
  render(element)
  return auth
}

describe('InvitePage', () => {
  it('a new person chooses a name and password, then lands in the organization', async () => {
    const user = userEvent.setup()
    const auth = renderPage({ ...invitation, accountExists: false })

    expect(await screen.findByRole('heading', { name: 'Join Rao Traders' })).toBeInTheDocument()
    await user.type(screen.getByLabelText(/Your name/), 'Ravi Kumar')
    await user.type(screen.getByLabelText(/Choose a password/), 'correct horse battery')
    await user.type(screen.getByLabelText(/Confirm password/), 'correct horse batteryy')
    await user.click(screen.getByRole('button', { name: 'Join Rao Traders' }))
    expect(screen.getByText('does not match the password')).toBeInTheDocument()
    expect(auth.acceptInvitation).not.toHaveBeenCalled()

    await user.type(screen.getByLabelText(/Choose a password/), 'y')
    await user.click(screen.getByRole('button', { name: 'Join Rao Traders' }))

    expect(auth.acceptInvitation).toHaveBeenCalledWith('tok123', {
      fullName: 'Ravi Kumar', password: 'correct horse batteryy',
    })
    expect(await screen.findByText('Dashboard')).toBeInTheDocument()
  })

  it('someone with an account only confirms their password', async () => {
    const user = userEvent.setup()
    const auth = renderPage({ ...invitation, accountExists: true })

    await user.type(await screen.findByLabelText(/Your password/), 'my existing password')
    expect(screen.queryByLabelText(/Your name/)).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Join Rao Traders' }))

    expect(auth.acceptInvitation).toHaveBeenCalledWith('tok123', { fullName: null, password: 'my existing password' })
  })

  it('explains a used or expired link', async () => {
    const error = Object.assign(new Error('404'), {
      response: { status: 404, data: { detail: 'This invitation link is not valid.' } },
    })
    renderPage(error)

    expect(await screen.findByRole('alert')).toHaveTextContent('This invitation link is not valid.')
    expect(screen.getByText(/Ask the person who invited you/)).toBeInTheDocument()
  })
})
