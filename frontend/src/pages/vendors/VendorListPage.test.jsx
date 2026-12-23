import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { listVendors } from '../../api/vendors'
import { renderWithRouter } from '../../test/renderWithRouter'
import VendorListPage from './VendorListPage'

// Replace the real API module: no HTTP requests, and each test decides the answer.
vi.mock('../../api/vendors', () => ({ listVendors: vi.fn() }))

function vendor(id, overrides = {}) {
  return {
    id,
    displayName: `Vendor ${id}`,
    companyName: null,
    contactPerson: null,
    email: null,
    phone: null,
    gstin: null,
    paymentTermsDays: 0,
    active: true,
    ...overrides,
  }
}

function page(pageNumber, vendors, totalElements) {
  return { content: vendors, page: pageNumber, size: 20, totalElements, totalPages: Math.ceil(totalElements / 20) }
}

function renderList(url = '/vendors') {
  return renderWithRouter(url, [{ path: '/vendors', element: <VendorListPage /> }])
}

describe('VendorListPage', () => {
  it('loads the first page and shows each vendor', async () => {
    listVendors.mockResolvedValue(
      page(0, [vendor(1, { displayName: 'SteelCo Supplies', contactPerson: 'Ravi Kumar', paymentTermsDays: 15 })], 1),
    )

    renderList()

    expect(await screen.findByRole('link', { name: 'SteelCo Supplies' })).toHaveAttribute('href', '/vendors/1')
    expect(screen.getByText('Ravi Kumar')).toBeInTheDocument()
    expect(screen.getByText('15 days')).toBeInTheDocument()
    expect(listVendors).toHaveBeenCalledWith({ page: 0, size: 20 })
  })

  it('pages forward: Next puts page=1 in the URL and requests page 1', async () => {
    const firstTwenty = Array.from({ length: 20 }, (_, i) => vendor(i + 1))
    const lastFive = Array.from({ length: 5 }, (_, i) => vendor(i + 21))
    listVendors.mockImplementation(async ({ page: requested }) =>
      requested === 0 ? page(0, firstTwenty, 25) : page(1, lastFive, 25),
    )

    renderList()
    expect(await screen.findByText('1–20 of 25')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Next' }))

    expect(await screen.findByText('21–25 of 25')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Vendor 25' })).toBeInTheDocument()
    expect(listVendors).toHaveBeenLastCalledWith({ page: 1, size: 20 })
    expect(screen.getByTestId('location')).toHaveTextContent('/vendors?page=1')
  })

  it('debounces the search: one request after typing stops, and back to page 0', async () => {
    listVendors.mockResolvedValue(page(0, [], 0))
    renderList('/vendors?page=2')
    await waitFor(() => expect(listVendors).toHaveBeenCalledTimes(1))

    await userEvent.type(screen.getByRole('searchbox', { name: 'Search vendors' }), 'ravi')

    await waitFor(() => expect(listVendors).toHaveBeenLastCalledWith({ search: 'ravi', page: 0, size: 20 }))
    expect(listVendors).toHaveBeenCalledTimes(2) // not one per keystroke
    expect(screen.getByTestId('location')).toHaveTextContent('/vendors?search=ravi')
  })

  it('reads filters from the URL, so a refreshed page keeps them', async () => {
    listVendors.mockResolvedValue(page(0, [], 0))

    renderList('/vendors?active=false')

    expect(await screen.findByText('No vendors match these filters.')).toBeInTheDocument()
    expect(screen.getByRole('combobox', { name: 'Status' })).toHaveValue('false')
    expect(listVendors).toHaveBeenCalledWith({ active: 'false', page: 0, size: 20 })
  })

  it("shows the server's Problem Details message when loading fails", async () => {
    listVendors.mockRejectedValue({ response: { status: 500, data: { detail: 'An unexpected error occurred.' } } })

    renderList()

    expect(await screen.findByRole('alert')).toHaveTextContent('An unexpected error occurred.')
  })
})
