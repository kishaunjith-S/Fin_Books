import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { listMyOrganizations } from '../../api/auth'
import { withAuth } from '../../test/withAuth'
import OrganizationSwitcher from './OrganizationSwitcher'

vi.mock('../../api/auth', () => ({ listMyOrganizations: vi.fn() }))

describe('OrganizationSwitcher', () => {
  it('shows just the name when there is one organization', async () => {
    listMyOrganizations.mockResolvedValue([{ organizationId: 10, name: 'Rao Traders', role: 'ADMIN' }])
    render(<MemoryRouter>{withAuth(<OrganizationSwitcher />).element}</MemoryRouter>)

    expect(await screen.findByText('Rao Traders')).toBeInTheDocument()
    expect(screen.queryByRole('combobox')).not.toBeInTheDocument()
  })

  it('switches to another organization', async () => {
    const user = userEvent.setup()
    listMyOrganizations.mockResolvedValue([
      { organizationId: 10, name: 'Rao Traders', role: 'ADMIN' },
      { organizationId: 20, name: 'Demo Company', role: 'VIEWER' },
    ])
    const { element, auth } = withAuth(<OrganizationSwitcher />)
    render(<MemoryRouter>{element}</MemoryRouter>)

    await user.selectOptions(await screen.findByLabelText('Organization'), '20')

    expect(auth.switchOrganization).toHaveBeenCalledWith(20)
  })
})
