import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { createItem, deleteItem, getItem } from '../../api/items'
import { renderWithRouter } from '../../test/renderWithRouter'
import ItemFormPage from './ItemFormPage'

vi.mock('../../api/items', () => ({
  getItem: vi.fn(),
  createItem: vi.fn(),
  updateItem: vi.fn(),
  setItemActive: vi.fn(),
  deleteItem: vi.fn(),
}))

const DESIGN = {
  id: 4,
  itemType: 'SERVICE',
  name: 'Website Design',
  sku: null,
  description: null,
  unit: 'project',
  hsnSacCode: '998314',
  sellingPrice: 25000,
  gstRate: 12,
  active: true,
}

function renderForm(url) {
  return renderWithRouter(url, [
    { path: '/items', element: <p>item list</p> },
    { path: '/items/new', element: <ItemFormPage /> },
    { path: '/items/:id', element: <ItemFormPage /> },
  ])
}

describe('ItemFormPage', () => {
  it('relabels the code field for services and checks it', async () => {
    const user = userEvent.setup()
    renderForm('/items/new')

    expect(screen.getByLabelText('HSN code')).toBeInTheDocument()
    await user.click(screen.getByLabelText('Service'))
    await user.type(screen.getByLabelText(/^name/i), 'Consulting')
    await user.type(screen.getByLabelText(/selling price/i), '5000')
    await user.type(screen.getByLabelText('SAC code'), '9608')
    await user.click(screen.getByRole('button', { name: 'Create item' }))

    expect(screen.getByLabelText('SAC code')).toHaveAccessibleDescription(
      'a service needs a SAC code, which starts with 99',
    )
    expect(createItem).not.toHaveBeenCalled()
  })

  it('sends the price as text and returns to the list with the item name', async () => {
    const user = userEvent.setup()
    createItem.mockResolvedValue({ ...DESIGN, id: 9, itemType: 'GOODS', name: 'Ball Pen' })
    renderForm('/items/new')

    await user.type(screen.getByLabelText(/^name/i), 'Ball Pen')
    await user.type(screen.getByLabelText(/selling price/i), '12.50')
    await user.selectOptions(screen.getByLabelText(/gst rate/i), '5')
    await user.click(screen.getByRole('button', { name: 'Create item' }))

    expect(await screen.findByText('item list')).toBeInTheDocument()
    expect(screen.getByTestId('location')).toHaveTextContent('/items|Saved "Ball Pen".')
    expect(createItem).toHaveBeenCalledWith(
      expect.objectContaining({ itemType: 'GOODS', name: 'Ball Pen', sellingPrice: '12.50', gstRate: '5' }),
    )
  })

  it('loads an item, keeps a rate that is no longer offered, and deletes after confirming', async () => {
    const user = userEvent.setup()
    getItem.mockResolvedValue(DESIGN)
    deleteItem.mockResolvedValue()
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    renderForm('/items/4')

    expect(await screen.findByRole('heading', { name: 'Website Design' })).toBeInTheDocument()
    expect(screen.getByLabelText('SAC code')).toHaveValue('998314')
    expect(screen.getByLabelText(/gst rate/i)).toHaveValue('12')

    await user.click(screen.getByRole('button', { name: 'Delete' }))

    expect(window.confirm).toHaveBeenCalledWith('Delete "Website Design" permanently? This cannot be undone.')
    expect(await screen.findByText('item list')).toBeInTheDocument()
    expect(screen.getByTestId('location')).toHaveTextContent('/items|Deleted "Website Design".')
  })
})
