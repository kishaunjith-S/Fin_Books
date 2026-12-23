import { screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { listItems } from '../../api/items'
import { renderWithRouter } from '../../test/renderWithRouter'
import ItemListPage from './ItemListPage'

vi.mock('../../api/items', () => ({ listItems: vi.fn() }))

const page = (content) => ({ content, page: 0, size: 20, totalElements: content.length, totalPages: 1 })

describe('ItemListPage', () => {
  it('shows prices in rupees and passes URL filters to the API', async () => {
    listItems.mockResolvedValue(
      page([
        { id: 1, itemType: 'SERVICE', name: 'Website Design', sku: null, unit: 'project',
          hsnSacCode: '998314', sellingPrice: 125000, gstRate: 18, active: true },
      ]),
    )
    renderWithRouter('/items?type=SERVICE', [{ path: '/items', element: <ItemListPage /> }])

    expect(await screen.findByRole('link', { name: 'Website Design' })).toBeInTheDocument()
    // Indian grouping: 1,25,000 (one lakh twenty-five thousand), not 125,000.
    expect(screen.getByText('₹1,25,000.00')).toBeInTheDocument()
    expect(screen.getByText('18%')).toBeInTheDocument()
    expect(screen.getByLabelText('Item type')).toHaveValue('SERVICE')
    expect(listItems).toHaveBeenCalledWith(expect.objectContaining({ type: 'SERVICE', page: 0 }))
  })
})
