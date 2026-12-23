import { screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { listInvoices } from '../../api/invoices'
import { renderWithRouter } from '../../test/renderWithRouter'
import InvoiceListPage from './InvoiceListPage'

vi.mock('../../api/invoices', () => ({ listInvoices: vi.fn() }))

const page = (content) => ({ content, page: 0, size: 20, totalElements: content.length, totalPages: 1 })
const row = (overrides) => ({
  id: 1, invoiceNumber: null, status: 'DRAFT', invoiceDate: '2026-12-23', dueDate: '2027-02-06',
  customerId: 75, customerName: 'Acme Private Limited', total: 1475, ...overrides,
})

describe('InvoiceListPage', () => {
  it('shows drafts without a number, overdue invoices in red, and passes the status filter', async () => {
    listInvoices.mockResolvedValue(page([
      row({ id: 15 }),
      row({ id: 12, invoiceNumber: 'INV-000001', status: 'ISSUED', dueDate: '2026-12-01' }),
    ]))
    renderWithRouter('/invoices?status=ISSUED', [{ path: '/invoices', element: <InvoiceListPage /> }])

    expect(await screen.findByRole('link', { name: 'Draft #15' })).toHaveAttribute('href', '/invoices/15')
    expect(screen.getByRole('link', { name: 'INV-000001' })).toBeInTheDocument()
    expect(screen.getByText('Overdue')).toBeInTheDocument()
    expect(screen.getAllByText('23 Dec 2026')).toHaveLength(2) // en-IN dates, not 12/23/2026
    expect(screen.getAllByText('₹1,475.00')).toHaveLength(2)
    expect(listInvoices).toHaveBeenCalledWith(expect.objectContaining({ status: 'ISSUED', page: 0 }))
  })
})
