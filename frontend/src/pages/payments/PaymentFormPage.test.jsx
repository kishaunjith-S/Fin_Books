import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { listCustomers } from '../../api/customers'
import { getInvoice, listInvoices } from '../../api/invoices'
import { recordPayment } from '../../api/payments'
import { renderWithRouter } from '../../test/renderWithRouter'
import PaymentFormPage from './PaymentFormPage'

vi.mock('../../api/customers', () => ({ listCustomers: vi.fn() }))
vi.mock('../../api/invoices', () => ({ listInvoices: vi.fn(), getInvoice: vi.fn() }))
vi.mock('../../api/payments', () => ({ recordPayment: vi.fn() }))

const page = (content) => ({ content, page: 0, size: 100, totalElements: content.length, totalPages: 1 })
const UNPAID = [
  { id: 12, invoiceNumber: 'INV-000001', invoiceDate: '2026-11-01', dueDate: '2026-12-01', total: 1475, balanceDue: 1475 },
  { id: 15, invoiceNumber: 'INV-000004', invoiceDate: '2026-12-10', dueDate: '2027-01-10', total: 500, balanceDue: 500 },
]

function renderForm(url = '/payments/new') {
  listCustomers.mockResolvedValue(page([{ id: 75, displayName: 'Acme Private Limited' }]))
  listInvoices.mockResolvedValue(page(UNPAID))
  return renderWithRouter(url, [
    { path: '/payments/new', element: <PaymentFormPage /> },
    { path: '/payments/:id', element: <p>payment page</p> },
  ])
}

describe('PaymentFormPage', () => {
  it('lists the customer\'s unpaid invoices oldest first and fills them oldest first', async () => {
    const user = userEvent.setup()
    renderForm()

    await user.selectOptions(await screen.findByLabelText(/customer/i), 'Acme Private Limited')
    expect(await screen.findByText('INV-000001')).toBeInTheDocument()
    expect(listInvoices).toHaveBeenCalledWith(expect.objectContaining({
      customerId: '75', unpaid: true, sort: ['invoiceDate,asc', 'id,asc'],
    }))

    await user.type(screen.getByLabelText(/amount received/i), '1600')
    expect(screen.getByTestId('unapplied')).toHaveTextContent('Not yet applied: ₹1,600.00')

    await user.click(screen.getByRole('button', { name: 'Apply oldest first' }))
    expect(screen.getByLabelText('Payment for INV-000001')).toHaveValue('1475.00')
    expect(screen.getByLabelText('Payment for INV-000004')).toHaveValue('125.00')
    expect(screen.getByTestId('unapplied')).toHaveTextContent('Fully applied')
  })

  it('records the payment and opens it', async () => {
    const user = userEvent.setup()
    recordPayment.mockResolvedValue({ id: 7, amount: 1600, customerName: 'Acme Private Limited' })
    renderForm()

    await user.selectOptions(await screen.findByLabelText(/customer/i), 'Acme Private Limited')
    await screen.findByText('INV-000001')
    await user.type(screen.getByLabelText(/amount received/i), '1600')
    await user.click(screen.getByRole('button', { name: 'Apply oldest first' }))
    await user.click(screen.getByRole('button', { name: 'Record payment' }))

    expect(await screen.findByText('payment page')).toBeInTheDocument()
    expect(recordPayment).toHaveBeenCalledWith(expect.objectContaining({
      customerId: 75,
      amount: '1600',
      allocations: [{ invoiceId: 12, amount: '1475.00' }, { invoiceId: 15, amount: '125.00' }],
    }))
    expect(screen.getByTestId('location')).toHaveTextContent('/payments/7|Recorded ₹1,600.00 from Acme Private Limited.')
  })

  it('stops a payment whose shares do not add up, without calling the server', async () => {
    const user = userEvent.setup()
    renderForm()

    await user.selectOptions(await screen.findByLabelText(/customer/i), 'Acme Private Limited')
    await screen.findByText('INV-000001')
    await user.type(screen.getByLabelText(/amount received/i), '1000')
    await user.type(screen.getByLabelText('Payment for INV-000001'), '900')
    await user.click(screen.getByRole('button', { name: 'Record payment' }))

    expect(screen.getByText('the amounts applied must add up to the payment amount')).toBeInTheDocument()
    expect(recordPayment).not.toHaveBeenCalled()
  })

  it('coming from an invoice starts with its customer and its balance applied to it', async () => {
    getInvoice.mockResolvedValue({ id: 12, customerId: 75, balanceDue: 1475 })
    renderForm('/payments/new?invoiceId=12')

    expect(await screen.findByLabelText('Payment for INV-000001')).toHaveValue('1475.00')
    expect(screen.getByLabelText(/amount received/i)).toHaveValue('1475.00')
    expect(screen.getByLabelText(/customer/i)).toHaveValue('75')
  })
})
