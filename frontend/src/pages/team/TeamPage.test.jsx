import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { changeRole, invite, listInvitations, listMembers, removeMember } from '../../api/team'
import { withAuth } from '../../test/withAuth'
import TeamPage from './TeamPage'

vi.mock('../../api/team', () => ({
  listMembers: vi.fn(),
  listInvitations: vi.fn(),
  changeRole: vi.fn(),
  removeMember: vi.fn(),
  invite: vi.fn(),
  newInvitationLink: vi.fn(),
  cancelInvitation: vi.fn(),
  invitationLink: (token) => `http://localhost/invite/${token}`,
}))

const members = [
  { id: 100, userId: 1, fullName: 'Asha Rao', email: 'asha@example.com', role: 'ADMIN', joinedAt: '2026-12-01T10:00:00Z' },
  { id: 101, userId: 2, fullName: 'Ravi Kumar', email: 'ravi@example.com', role: 'VIEWER', joinedAt: '2026-12-02T10:00:00Z' },
]

function renderPage(role = 'ADMIN') {
  listMembers.mockResolvedValue(members)
  listInvitations.mockResolvedValue([])
  render(<MemoryRouter>{withAuth(<TeamPage />, { role }).element}</MemoryRouter>)
}

describe('TeamPage', () => {
  it('lets an admin change other people’s roles, but not their own', async () => {
    const user = userEvent.setup()
    changeRole.mockResolvedValue({})
    renderPage()

    const ravisRole = await screen.findByLabelText('Role of Ravi Kumar')
    expect(screen.queryByLabelText('Role of Asha Rao')).not.toBeInTheDocument()
    await user.selectOptions(ravisRole, 'ACCOUNTANT')

    expect(changeRole).toHaveBeenCalledWith(101, 'ACCOUNTANT')
    expect(await screen.findByText('Ravi Kumar is now accountant.')).toBeInTheDocument()
  })

  it('shows the server’s reason when a change is refused', async () => {
    const user = userEvent.setup()
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    removeMember.mockRejectedValue({ response: { status: 409, data: { detail: 'An organization needs at least one admin' } } })
    renderPage()

    const ashasRow = (await screen.findByText('asha@example.com')).closest('tr')
    await user.click(within(ashasRow).getByRole('button', { name: 'Leave' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('needs at least one admin')
  })

  it('shows a new invitation link once, ready to copy', async () => {
    const user = userEvent.setup()
    invite.mockResolvedValue({ id: 5, email: 'neha@example.com', role: 'ACCOUNTANT', token: 'abc123' })
    renderPage()

    await user.type(await screen.findByLabelText('Email to invite'), 'neha@example.com')
    await user.click(screen.getByRole('button', { name: 'Create link' }))

    expect(invite).toHaveBeenCalledWith('neha@example.com', 'ACCOUNTANT')
    expect(await screen.findByLabelText('Invitation link')).toHaveValue('http://localhost/invite/abc123')
  })

  it('shows a viewer the team without any controls or invitations', async () => {
    renderPage('VIEWER')

    expect(await screen.findByText('Ravi Kumar')).toBeInTheDocument()
    expect(screen.queryByRole('combobox')).not.toBeInTheDocument()
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
    expect(listInvitations).not.toHaveBeenCalled()
  })
})
