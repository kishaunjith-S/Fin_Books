import { screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { renderWithRouter } from '../../test/renderWithRouter'
import { withAuth } from '../../test/withAuth'
import Sidebar from './Sidebar'

function renderAs(role) {
  renderWithRouter('/', [{ path: '/', element: withAuth(<Sidebar />, { role }).element }])
}

describe('Sidebar', () => {
  it('shows Activity to admins', () => {
    renderAs('ADMIN')
    expect(screen.getByRole('link', { name: 'Activity' })).toHaveAttribute('href', '/activity')
  })

  it.each(['ACCOUNTANT', 'VIEWER'])('hides Activity from %s', (role) => {
    renderAs(role)
    expect(screen.getByRole('link', { name: 'Team' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Activity' })).not.toBeInTheDocument()
  })
})
