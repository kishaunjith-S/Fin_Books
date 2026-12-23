import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { listExpenseCategories } from '../../api/expenseCategories'
import { createExpense, getExpense, previewExpenseTax } from '../../api/expenses'
import { listVendors } from '../../api/vendors'
import { renderWithRouter } from '../../test/renderWithRouter'
import ExpenseFormPage from './ExpenseFormPage'

vi.mock('../../api/expenses', () => ({
  getExpense: vi.fn(),
  createExpense: vi.fn(),
  updateExpense: vi.fn(),
  deleteExpense: vi.fn(),
  previewExpenseTax: vi.fn(),
}))
vi.mock('../../api/expenseCategories', () => ({ listExpenseCategories: vi.fn() }))
vi.mock('../../api/vendors', () => ({ listVendors: vi.fn() }))

const page = (content) => ({ content, page: 0, size: 100, totalElements: content.length, totalPages: 1 })
const CATEGORIES = [
  { id: 3, name: 'Office supplies', active: true },
  { id: 4, name: 'Old category', active: false },
]
const VENDORS = [
  { id: 8, displayName: 'Croma Retail', gstin: '29ABCDE1234F1Z5', active: true },
  { id: 9, displayName: 'Corner Shop', gstin: null, active: true },
]

function renderForm(url) {
  listExpenseCategories.mockResolvedValue(CATEGORIES)
  listVendors.mockResolvedValue(page(VENDORS))
  return renderWithRouter(url, [
    { path: '/expenses', element: <p>expense list</p> },
    { path: '/expenses/new', element: <ExpenseFormPage /> },
    { path: '/expenses/:id', element: <ExpenseFormPage /> },
  ])
}

describe('ExpenseFormPage', () => {
  it('shows the backend\'s tax for the vendor and amount, then saves', async () => {
    const user = userEvent.setup()
    previewExpenseTax.mockResolvedValue({
      amount: 1000, gstRate: 18, cgstAmount: 90, sgstAmount: 90, igstAmount: 0, total: 1180,
    })
    createExpense.mockResolvedValue({ id: 5, description: 'Laptop', categoryName: 'Office supplies' })
    renderForm('/expenses/new')

    await user.selectOptions(await screen.findByLabelText(/category/i), 'Office supplies')
    expect(screen.queryByRole('option', { name: /old category/i })).not.toBeInTheDocument()
    await user.selectOptions(screen.getByLabelText(/vendor/i), 'Croma Retail')
    await user.type(screen.getByLabelText(/description/i), 'Laptop')
    await user.type(screen.getByLabelText(/amount/i), '1000')

    const summary = await screen.findByTestId('tax-summary')
    expect(summary).toHaveTextContent('CGST (9%)₹90.00')
    expect(summary).toHaveTextContent('Total₹1,180.00')
    await waitFor(() => expect(previewExpenseTax).toHaveBeenLastCalledWith(
      { vendorId: 8, amount: '1000', gstRate: '18' }, expect.anything()))

    await user.click(screen.getByRole('button', { name: 'Save expense' }))

    expect(await screen.findByText('expense list')).toBeInTheDocument()
    expect(createExpense).toHaveBeenCalledWith(expect.objectContaining({ categoryId: 3, vendorId: 8, amount: '1000' }))
    expect(screen.getByTestId('location')).toHaveTextContent('/expenses|Saved "Laptop".')
  })

  it('turns GST off for a vendor without a GSTIN', async () => {
    const user = userEvent.setup()
    renderForm('/expenses/new')

    const rate = await screen.findByLabelText(/gst rate/i)
    expect(rate).toBeDisabled() // no vendor chosen yet
    expect(screen.getByText('No GST without a GST-registered vendor')).toBeInTheDocument()

    await user.selectOptions(screen.getByLabelText(/vendor/i), 'Croma Retail')
    expect(rate).toBeEnabled()

    await user.selectOptions(screen.getByLabelText(/vendor/i), 'Corner Shop')
    expect(rate).toBeDisabled()
    expect(screen.getByText('No GST: this vendor has no GSTIN')).toBeInTheDocument()
  })

  it('stops an expense without a category, before asking the server', async () => {
    const user = userEvent.setup()
    renderForm('/expenses/new')

    await user.type(await screen.findByLabelText(/amount/i), '50')
    await user.click(screen.getByRole('button', { name: 'Save expense' }))

    expect(screen.getByText('choose a category')).toBeInTheDocument()
    expect(createExpense).not.toHaveBeenCalled()
  })

  it('editing keeps a category that has been deactivated since', async () => {
    getExpense.mockResolvedValue({
      id: 5, expenseDate: '2026-12-01', categoryId: 4, categoryName: 'Old category', vendorId: null, vendorName: null,
      description: 'Desk', amount: 2000, gstRate: 0, cgstAmount: 0, sgstAmount: 0, igstAmount: 0, total: 2000,
      mode: 'CASH', reference: null, notes: null,
    })
    previewExpenseTax.mockResolvedValue({ amount: 2000, gstRate: 0, cgstAmount: 0, sgstAmount: 0, igstAmount: 0, total: 2000 })
    renderForm('/expenses/5')

    expect(await screen.findByRole('heading', { name: 'Desk' })).toBeInTheDocument()
    await waitFor(() => expect(screen.getByLabelText(/category/i)).toHaveValue('4'))
    expect(screen.getByRole('option', { name: 'Old category (inactive)' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /mark as/i })).not.toBeInTheDocument() // expenses have no status
  })
})
