import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { describe, expect, it } from 'vitest'
import { renderWithRouter } from '../../test/renderWithRouter'
import { withAuth } from '../../test/withAuth'
import MobileNav from './MobileNav'

// A stand-in for the top bar's menu button, so the test drives the drawer the way AppLayout does.
function Harness() {
  const [open, setOpen] = useState(false)
  return (
    <>
      <button type="button" onClick={() => setOpen(true)}>Open menu</button>
      <MobileNav open={open} onClose={() => setOpen(false)} />
    </>
  )
}

function renderDrawer() {
  renderWithRouter('/', [
    { path: '/', element: withAuth(<Harness />).element },
    { path: '/invoices', element: withAuth(<Harness />).element },
  ])
}

describe('MobileNav', () => {
  it('opens as a dialog, moves focus into it and stops the page scrolling', async () => {
    const user = userEvent.setup()
    renderDrawer()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Open menu' }))

    expect(screen.getByRole('dialog', { name: 'Menu' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Dashboard' })).toHaveFocus()
    expect(document.body.style.overflow).toBe('hidden')
  })

  it('closes on Escape and gives the page its scrolling back', async () => {
    const user = userEvent.setup()
    renderDrawer()
    await user.click(screen.getByRole('button', { name: 'Open menu' }))

    await user.keyboard('{Escape}')

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(document.body.style.overflow).toBe('')
  })

  it('closes after picking a page', async () => {
    const user = userEvent.setup()
    renderDrawer()
    await user.click(screen.getByRole('button', { name: 'Open menu' }))

    await user.click(screen.getByRole('link', { name: 'Invoices' }))

    expect(screen.getByTestId('location')).toHaveTextContent('/invoices')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('closes from its close button', async () => {
    const user = userEvent.setup()
    renderDrawer()
    await user.click(screen.getByRole('button', { name: 'Open menu' }))

    await user.click(screen.getByRole('button', { name: 'Close menu' }))

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })
})
