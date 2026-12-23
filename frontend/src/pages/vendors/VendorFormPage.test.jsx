import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { createVendor, deleteVendor, getVendor, setVendorActive } from '../../api/vendors'
import { renderWithRouter } from '../../test/renderWithRouter'
import VendorFormPage from './VendorFormPage'

vi.mock('../../api/vendors', () => ({
  getVendor: vi.fn(),
  createVendor: vi.fn(),
  updateVendor: vi.fn(),
  setVendorActive: vi.fn(),
  deleteVendor: vi.fn(),
}))

const STEELCO = {
  id: 7,
  displayName: 'SteelCo Supplies',
  companyName: null,
  contactPerson: 'Ravi Kumar',
  email: 'sales@steelco.in',
  phone: null,
  gstin: '27ABCDE1234F1Z5',
  stateCode: '27',
  addressLine1: null,
  addressLine2: null,
  city: 'Pune',
  postalCode: null,
  paymentTermsDays: 15,
  active: true,
}

function renderForm(url) {
  return renderWithRouter(url, [
    { path: '/vendors', element: <p>vendor list</p> },
    { path: '/vendors/new', element: <VendorFormPage /> },
    { path: '/vendors/:id', element: <VendorFormPage /> },
  ])
}

const user = () => userEvent.setup()

describe('VendorFormPage: new vendor', () => {
  it('shows field errors in the browser and does not call the API', async () => {
    renderForm('/vendors/new')

    await user().click(screen.getByRole('button', { name: 'Create vendor' }))

    expect(screen.getByLabelText(/display name/i)).toHaveAccessibleDescription('must not be blank')
    expect(screen.getByLabelText(/vendor's state/i)).toHaveAccessibleDescription('must not be blank')
    expect(createVendor).not.toHaveBeenCalled()
  })

  it('fills the state from the GSTIN and clears its error', async () => {
    const u = user()
    renderForm('/vendors/new')
    await u.click(screen.getByRole('button', { name: 'Create vendor' }))

    await u.type(screen.getByLabelText('GSTIN'), '27abcde1234f1z5')

    const state = screen.getByLabelText(/vendor's state/i)
    expect(state).toHaveValue('27')
    expect(state).not.toHaveAccessibleDescription('must not be blank')
  })

  it('sends the form and returns to the list with a message', async () => {
    const u = user()
    createVendor.mockResolvedValue({ ...STEELCO, displayName: 'Anita Traders' })
    renderForm('/vendors/new')

    await u.type(screen.getByLabelText(/display name/i), 'Anita Traders')
    await u.type(screen.getByLabelText(/contact person/i), 'Anita Rao')
    await u.selectOptions(screen.getByLabelText(/vendor's state/i), '29')
    await u.click(screen.getByRole('button', { name: 'Create vendor' }))

    expect(await screen.findByText('vendor list')).toBeInTheDocument()
    expect(screen.getByTestId('location')).toHaveTextContent('/vendors|Saved "Anita Traders".')
    expect(createVendor).toHaveBeenCalledWith(
      expect.objectContaining({ displayName: 'Anita Traders', contactPerson: 'Anita Rao', stateCode: '29', paymentTermsDays: 0 }),
    )
  })

  it("puts the backend's 400 fieldErrors next to the matching inputs", async () => {
    const u = user()
    createVendor.mockRejectedValue({
      response: {
        status: 400,
        data: { detail: 'One or more fields are invalid.', fieldErrors: { email: 'must be a well-formed email address' } },
      },
    })
    renderForm('/vendors/new')

    await u.type(screen.getByLabelText(/display name/i), 'Anita Traders')
    await u.type(screen.getByLabelText('Email'), 'anita@traders.example')
    await u.selectOptions(screen.getByLabelText(/vendor's state/i), '29')
    await u.click(screen.getByRole('button', { name: 'Create vendor' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('One or more fields are invalid.')
    expect(screen.getByLabelText('Email')).toHaveAccessibleDescription('must be a well-formed email address')
    expect(screen.getByRole('button', { name: 'Create vendor' })).toBeEnabled() // can try again
  })

  it('shows a 409 conflict above the form', async () => {
    const u = user()
    createVendor.mockRejectedValue({
      response: { status: 409, data: { detail: "A vendor named 'SteelCo Supplies' already exists" } },
    })
    renderForm('/vendors/new')

    await u.type(screen.getByLabelText(/display name/i), 'SteelCo Supplies')
    await u.selectOptions(screen.getByLabelText(/vendor's state/i), '27')
    await u.click(screen.getByRole('button', { name: 'Create vendor' }))

    expect(await screen.findByRole('alert')).toHaveTextContent("A vendor named 'SteelCo Supplies' already exists")
  })
})

describe('VendorFormPage: existing vendor', () => {
  it('loads the vendor into the form', async () => {
    getVendor.mockResolvedValue(STEELCO)

    renderForm('/vendors/7')

    expect(await screen.findByRole('heading', { name: 'SteelCo Supplies' })).toBeInTheDocument()
    expect(getVendor).toHaveBeenCalledWith('7')
    expect(screen.getByLabelText(/contact person/i)).toHaveValue('Ravi Kumar')
    expect(screen.getByLabelText(/payment terms/i)).toHaveValue(15)
    expect(screen.getByLabelText('PIN code')).toHaveValue('') // null from the API becomes ""
  })

  it('marks the vendor inactive', async () => {
    getVendor.mockResolvedValue(STEELCO)
    setVendorActive.mockResolvedValue({ ...STEELCO, active: false })
    renderForm('/vendors/7')

    await user().click(await screen.findByRole('button', { name: 'Mark as inactive' }))

    expect(setVendorActive).toHaveBeenCalledWith('7', false)
    expect(await screen.findByText('Inactive')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Mark as active' })).toBeInTheDocument()
  })

  it('deletes only after the user confirms', async () => {
    const u = user()
    getVendor.mockResolvedValue(STEELCO)
    deleteVendor.mockResolvedValue(undefined)
    const confirm = vi.spyOn(window, 'confirm')
    renderForm('/vendors/7')
    const deleteButton = await screen.findByRole('button', { name: 'Delete' })

    confirm.mockReturnValueOnce(false)
    await u.click(deleteButton)
    expect(deleteVendor).not.toHaveBeenCalled()

    confirm.mockReturnValueOnce(true)
    await u.click(deleteButton)
    expect(deleteVendor).toHaveBeenCalledWith('7')
    expect(await screen.findByText('vendor list')).toBeInTheDocument()
    expect(screen.getByTestId('location')).toHaveTextContent('Deleted "SteelCo Supplies".')
  })

  it('shows the 404 message for an unknown vendor', async () => {
    getVendor.mockRejectedValue({ response: { status: 404, data: { detail: 'Vendor with id 999 was not found' } } })

    renderForm('/vendors/999')

    expect(await screen.findByRole('alert')).toHaveTextContent('Vendor with id 999 was not found')
    expect(screen.getByRole('link', { name: 'Back to vendors' })).toHaveAttribute('href', '/vendors')
  })
})
