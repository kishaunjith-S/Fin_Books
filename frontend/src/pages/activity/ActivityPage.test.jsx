import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { listAuditEvents } from '../../api/audit'
import { renderWithRouter } from '../../test/renderWithRouter'
import ActivityPage from './ActivityPage'

vi.mock('../../api/audit', () => ({ listAuditEvents: vi.fn() }))

const event = (id, action, entityType, entityId, summary, userName = 'Asha Rao') => ({
  id, createdAt: '2026-12-24T05:11:00Z', userName, action, entityType, entityId, summary,
})

const page = (content, extra = {}) => ({ content, page: 0, size: 50, totalElements: content.length, totalPages: 1, ...extra })

beforeEach(() => {
  listAuditEvents.mockReset()
})

describe('ActivityPage', () => {
  it('lists who did what and links to records that still exist', async () => {
    listAuditEvents.mockResolvedValue(page([
      event(3, 'INVOICE_DELETED', 'INVOICE', 9, 'Deleted a draft invoice to Acme for ₹1,180.00'),
      event(2, 'INVOICE_ISSUED', 'INVOICE', 7, 'Issued INV-000007 to Acme for ₹1,180.00', 'Ravi Kumar'),
      event(1, 'MEMBER_REMOVED', 'MEMBER', 4, 'Removed Old Hand (old@example.com) from the organization', null),
    ]))
    renderWithRouter('/activity', [{ path: '/activity', element: <ActivityPage /> }])

    const issued = await screen.findByRole('link', { name: 'Issued INV-000007 to Acme for ₹1,180.00' })
    expect(issued).toHaveAttribute('href', '/invoices/7')
    expect(screen.getByText(/Ravi Kumar ·/)).toBeInTheDocument()
    // Gone records are plain text, not a link to a page that no longer exists.
    expect(screen.getByText('Deleted a draft invoice to Acme for ₹1,180.00').closest('a')).toBeNull()
    expect(screen.getByText(/Removed Old Hand/).closest('a')).toBeNull()
    expect(screen.getByText(/A deleted user ·/)).toBeInTheDocument()
    expect(screen.getAllByText(/24 Dec 2026/)).toHaveLength(3)
    expect(listAuditEvents).toHaveBeenCalledWith({ page: 0 })
  })

  it('pages through older activity', async () => {
    const user = userEvent.setup()
    listAuditEvents.mockImplementation(({ page: number }) => Promise.resolve(page(
      [event(100 - number, 'JOURNAL_POSTED', 'JOURNAL', 5, `Posted journal on page ${number + 1}`)],
      { page: number, totalElements: 60, totalPages: 2 })))
    renderWithRouter('/activity', [{ path: '/activity', element: <ActivityPage /> }])

    expect(await screen.findByText('Posted journal on page 1')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /next/i }))
    expect(await screen.findByText('Posted journal on page 2')).toBeInTheDocument()
    expect(listAuditEvents).toHaveBeenLastCalledWith({ page: 1 })
  })

  it('shows the server’s refusal to someone who is not an admin', async () => {
    listAuditEvents.mockRejectedValue({ response: { status: 403, data: { detail: 'Only admins can do this' } } })
    renderWithRouter('/activity', [{ path: '/activity', element: <ActivityPage /> }])

    expect(await screen.findByRole('alert')).toHaveTextContent(/admin/i)
    expect(screen.queryByText('Loading…')).not.toBeInTheDocument()
  })
})
