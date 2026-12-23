import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import {
  createExpenseCategory,
  deleteExpenseCategory,
  listExpenseCategories,
  renameExpenseCategory,
} from '../../api/expenseCategories'
import { renderWithRouter } from '../../test/renderWithRouter'
import ExpenseCategoriesPage from './ExpenseCategoriesPage'

vi.mock('../../api/expenseCategories', () => ({
  listExpenseCategories: vi.fn(),
  createExpenseCategory: vi.fn(),
  renameExpenseCategory: vi.fn(),
  setExpenseCategoryActive: vi.fn(),
  deleteExpenseCategory: vi.fn(),
}))

function renderPage() {
  listExpenseCategories.mockResolvedValue([
    { id: 3, name: 'Rent', active: true },
    { id: 4, name: 'Travel', active: true },
  ])
  return renderWithRouter('/expenses/categories', [
    { path: '/expenses/categories', element: <ExpenseCategoriesPage /> },
  ])
}

describe('ExpenseCategoriesPage', () => {
  it('adds and renames categories, keeping them in name order', async () => {
    const user = userEvent.setup()
    createExpenseCategory.mockResolvedValue({ id: 12, name: 'Fuel', active: true })
    renameExpenseCategory.mockResolvedValue({ id: 4, name: 'Business travel', active: true })
    renderPage()

    await user.type(await screen.findByLabelText('New category name'), 'Fuel')
    await user.click(screen.getByRole('button', { name: 'Add' }))
    expect(await screen.findByText('Added "Fuel".')).toBeInTheDocument()

    const renameButtons = screen.getAllByRole('button', { name: 'Rename' })
    await user.click(renameButtons[2]) // Fuel, Rent, Travel → Travel
    const input = screen.getByLabelText('New name for Travel')
    await user.clear(input)
    await user.type(input, 'Business travel')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(renameExpenseCategory).toHaveBeenCalledWith(4, 'Business travel')
    const names = screen.getAllByRole('listitem').map((item) => item.textContent.split('Rename')[0])
    expect(names).toEqual(['Business travel', 'Fuel', 'Rent'])
  })

  it('shows why a category in use cannot be deleted', async () => {
    const user = userEvent.setup()
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    deleteExpenseCategory.mockRejectedValue({
      response: { status: 409, data: { detail: "Category 'Rent' has expenses, so it cannot be deleted; deactivate it instead" } },
    })
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Delete Rent' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('deactivate it instead')
    expect(screen.getByText('Rent')).toBeInTheDocument()
  })
})
