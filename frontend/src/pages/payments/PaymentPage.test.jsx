import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { deletePayment, getPayment } from '../../api/payments'
import { renderWithRouter } from '../../test/renderWithRouter'
import PaymentPage from './PaymentPage'

vi.mock('../../api/payments', () => ({ getPayment: vi.fn(), deletePayment: vi.fn() }))

const PAYMENT = {
  id: 7, customerId: 75, customerName: 'Acme Private Limited', paymentDate: '2026-12-23', amount: 1600,
  mode: 'UPI', reference: 'UTR9', notes: null, createdAt: '2026-12-23T10:00:00Z',
  allocations: [
    { invoiceId: 12, invoiceNumber: 'INV-000001', invoiceDate: '2026-11-01', invoiceTotal: 1475, amount: 1475 },
    { invoiceId: 15, invoiceNumber: 'INV-000004', invoiceDate: '2026-12-10', invoiceTotal: 500, amount: 125 },
  ],
}

describe('PaymentPage', () => {
  it('shows the split and deletes after confirming', async () => {
    const user = userEvent.setup()
    getPayment.mockResolvedValue(PAYMENT)
    deletePayment.mockResolvedValue()
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    renderWithRouter('/payments/7', [
      { path: '/payments', element: <p>payment list</p> },
      { path: '/payments/:id', element: <PaymentPage /> },
    ])

    expect(await screen.findByRole('link', { name: 'INV-000004' })).toHaveAttribute('href', '/invoices/15')
    expect(screen.getByText('₹125.00')).toBeInTheDocument()
    expect(screen.getByText('UPI')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Delete payment' }))

    expect(window.confirm).toHaveBeenCalledWith(
      'Delete this payment of ₹1,600.00? The invoices it paid will owe that money again. This cannot be undone.')
    expect(await screen.findByText('payment list')).toBeInTheDocument()
    expect(deletePayment).toHaveBeenCalledWith(7)
  })
})
