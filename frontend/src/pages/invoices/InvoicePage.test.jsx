import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { listCustomers } from '../../api/customers'
import { createInvoice, downloadInvoicePdf, getInvoice, issueInvoice, previewInvoice, voidInvoice } from '../../api/invoices'
import { listItems } from '../../api/items'
import { listPaymentsForInvoice } from '../../api/payments'
import { renderWithRouter } from '../../test/renderWithRouter'
import { saveFile } from '../../utils/saveFile'
import InvoicePage from './InvoicePage'

vi.mock('../../api/invoices', () => ({
  getInvoice: vi.fn(),
  createInvoice: vi.fn(),
  updateInvoice: vi.fn(),
  previewInvoice: vi.fn(),
  issueInvoice: vi.fn(),
  voidInvoice: vi.fn(),
  deleteInvoice: vi.fn(),
  downloadInvoicePdf: vi.fn(),
}))
vi.mock('../../api/customers', () => ({ listCustomers: vi.fn() }))
vi.mock('../../api/items', () => ({ listItems: vi.fn() }))
vi.mock('../../api/payments', () => ({ listPaymentsForInvoice: vi.fn() }))
vi.mock('../../utils/saveFile', () => ({ saveFile: vi.fn() }))

const page = (content) => ({ content, page: 0, size: 100, totalElements: content.length, totalPages: 1 })
const ACME = { id: 75, displayName: 'Acme Private Limited', stateCode: '29', paymentTermsDays: 45 }
const PEN = { id: 5, name: 'Ball Pen', description: null, hsnSacCode: '9608', unit: 'pcs', sellingPrice: 12.5, gstRate: 18 }

/** What the backend's preview answers for 100 pens at ₹12.50, 18%, same state. */
const PREVIEW = {
  id: null, status: 'DRAFT', customerName: 'Acme Private Limited', organizationName: 'Demo Company',
  organizationGstin: '29AAAAA0000A1Z5',
  subtotal: 1250, cgstAmount: 112.5, sgstAmount: 112.5, igstAmount: 0, total: 1475,
  lines: [{ amount: 1250 }],
}

const ISSUED = {
  ...PREVIEW, id: 12, status: 'ISSUED', invoiceNumber: 'INV-000003', customerId: 75,
  invoiceDate: '2026-11-01', dueDate: '2026-12-01', customerGstin: '29ABCDE1234F1Z5',
  billingCity: 'Bengaluru', organizationStateCode: '29', placeOfSupply: '29', notes: null,
  issuedAt: '2026-11-01T10:00:00Z', voidedAt: null,
  lines: [{ id: 1, lineNumber: 1, itemId: 5, name: 'Ball Pen', description: null, hsnSacCode: '9608', unit: 'pcs',
    quantity: 100, unitPrice: 12.5, gstRate: 18, amount: 1250, cgstAmount: 112.5, sgstAmount: 112.5, igstAmount: 0 }],
}

function renderPage(url) {
  listCustomers.mockResolvedValue(page([ACME]))
  listItems.mockResolvedValue(page([PEN]))
  listPaymentsForInvoice.mockResolvedValue([])
  return renderWithRouter(url, [
    { path: '/invoices', element: <p>invoice list</p> },
    { path: '/invoices/new', element: <InvoicePage /> },
    { path: '/invoices/:id', element: <InvoicePage /> },
  ])
}

/** Picks Acme and the pen on line 1, then types a quantity of 100. */
async function fillPenInvoice(user) {
  await user.selectOptions(await screen.findByLabelText(/customer/i), 'Acme Private Limited')
  await user.selectOptions(screen.getByLabelText('Line 1 item'), 'Ball Pen')
  await user.clear(screen.getByLabelText('Line 1 quantity'))
  await user.type(screen.getByLabelText('Line 1 quantity'), '100')
}

describe('InvoicePage (editor)', () => {
  it('fills the line from the item and the dates from the customer', async () => {
    const user = userEvent.setup()
    previewInvoice.mockResolvedValue(PREVIEW)
    renderPage('/invoices/new')

    await fillPenInvoice(user)

    expect(screen.getByLabelText('Line 1 name')).toHaveValue('Ball Pen')
    expect(screen.getByLabelText('Line 1 HSN/SAC code')).toHaveValue('9608')
    expect(screen.getByLabelText('Line 1 unit price')).toHaveValue('12.5')
    expect(screen.getByLabelText('Line 1 GST rate')).toHaveValue('18')
    expect(screen.getByLabelText(/place of supply/i)).toHaveValue('29')
    // Due date = invoice date (today) + Acme's 45 days; just check it was filled.
    expect(screen.getByLabelText(/due date/i)).not.toHaveValue('')
  })

  it('shows the totals the backend worked out, after the typing stops', async () => {
    const user = userEvent.setup()
    previewInvoice.mockResolvedValue(PREVIEW)
    renderPage('/invoices/new')

    await screen.findByLabelText(/customer/i)
    expect(previewInvoice).not.toHaveBeenCalled() // no customer yet: nothing to preview
    await fillPenInvoice(user)

    expect(await screen.findByText('₹1,475.00')).toBeInTheDocument()
    const totalsBox = screen.getByLabelText('Totals')
    expect(within(totalsBox).getByText('CGST')).toBeInTheDocument()
    expect(within(totalsBox).queryByText('IGST')).not.toBeInTheDocument()
    expect(screen.getByTestId('line-1-amount')).toHaveTextContent('₹1,250.00')

    // The last preview was for what is on screen now, with money as text.
    expect(previewInvoice).toHaveBeenLastCalledWith(
      expect.objectContaining({
        customerId: 75,
        lines: [expect.objectContaining({ itemId: 5, quantity: '100', unitPrice: '12.5', gstRate: '18' })],
      }),
      expect.any(AbortSignal),
    )
  })

  it('puts the backend\'s line errors on the right row', async () => {
    const user = userEvent.setup()
    previewInvoice.mockResolvedValue(PREVIEW)
    createInvoice.mockRejectedValue({
      response: { status: 400, data: { detail: 'Validation failed', fieldErrors: { 'lines[1].unitPrice': 'is too large' } } },
    })
    renderPage('/invoices/new')

    await fillPenInvoice(user)
    await user.click(screen.getByRole('button', { name: '+ Add line' }))
    await user.type(screen.getByLabelText('Line 2 name'), 'Courier')
    await user.type(screen.getByLabelText('Line 2 unit price'), '250')
    await user.click(screen.getByRole('button', { name: 'Save draft' }))

    expect(await screen.findByLabelText('Line 2 unit price')).toHaveAccessibleDescription('is too large')
    expect(screen.getByLabelText('Line 1 unit price')).not.toHaveAccessibleDescription()
    expect(screen.getByRole('alert')).toHaveTextContent('Validation failed')
  })

  it('issuing saves the draft first, then opens the issued invoice', async () => {
    const user = userEvent.setup()
    previewInvoice.mockResolvedValue(PREVIEW)
    createInvoice.mockResolvedValue({ ...PREVIEW, id: 12 })
    issueInvoice.mockResolvedValue(ISSUED)
    getInvoice.mockResolvedValue(ISSUED)
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    renderPage('/invoices/new')

    await fillPenInvoice(user)
    await user.click(screen.getByRole('button', { name: 'Issue invoice' }))

    expect(await screen.findByRole('heading', { name: 'INV-000003' })).toBeInTheDocument()
    expect(issueInvoice).toHaveBeenCalledWith(12)
    expect(screen.getByTestId('location')).toHaveTextContent('/invoices/12|Issued invoice INV-000003.')
  })

  it('does nothing when the user cancels the issue question', async () => {
    const user = userEvent.setup()
    previewInvoice.mockResolvedValue(PREVIEW)
    vi.spyOn(window, 'confirm').mockReturnValue(false)
    renderPage('/invoices/new')

    await fillPenInvoice(user)
    await user.click(screen.getByRole('button', { name: 'Issue invoice' }))

    expect(createInvoice).not.toHaveBeenCalled()
    expect(issueInvoice).not.toHaveBeenCalled()
  })
})

describe('InvoicePage (issued invoice)', () => {
  it('is read-only, shows overdue past the due date, and can be voided', async () => {
    const user = userEvent.setup()
    getInvoice.mockResolvedValue(ISSUED)
    voidInvoice.mockResolvedValue({ ...ISSUED, status: 'VOID', voidedAt: '2026-12-23T09:00:00Z' })
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    renderPage('/invoices/12')

    expect(await screen.findByRole('heading', { name: 'INV-000003' })).toBeInTheDocument()
    expect(screen.getByText('Overdue')).toBeInTheDocument() // due 1 Dec 2026, still owed
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument()
    expect(screen.getByText('GSTIN 29AAAAA0000A1Z5')).toBeInTheDocument()
    expect(screen.getByText('Demo Company')).toBeInTheDocument() // the name copied onto the invoice

    await user.click(screen.getByRole('button', { name: 'Void invoice' }))

    expect(voidInvoice).toHaveBeenCalledWith(12)
    expect(await screen.findByText('Voided invoice INV-000003.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Void invoice' })).not.toBeInTheDocument()
    expect(screen.queryByText('Overdue')).not.toBeInTheDocument()
  })

  it('downloads the PDF under the invoice number, and shows why when it cannot', async () => {
    const user = userEvent.setup()
    const pdf = new Blob(['%PDF-'], { type: 'application/pdf' })
    getInvoice.mockResolvedValue(ISSUED)
    downloadInvoicePdf.mockResolvedValueOnce(pdf)
    renderPage('/invoices/12')

    await user.click(await screen.findByRole('button', { name: 'Download PDF' }))
    expect(downloadInvoicePdf).toHaveBeenCalledWith(12)
    expect(saveFile).toHaveBeenCalledWith(pdf, 'INV-000003.pdf')

    downloadInvoicePdf.mockRejectedValueOnce({ response: { status: 409, data: { detail: 'Not available' } } })
    await user.click(screen.getByRole('button', { name: 'Download PDF' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Not available')
  })

  it('a partly paid invoice shows its payments, its balance and a Record payment link', async () => {
    getInvoice.mockResolvedValue({ ...ISSUED, status: 'PARTIALLY_PAID', amountPaid: 1000, balanceDue: 475 })
    renderPage('/invoices/12')
    listPaymentsForInvoice.mockResolvedValue([
      { paymentId: 7, paymentDate: '2026-12-20', mode: 'UPI', reference: 'UTR9', amountApplied: 1000 },
    ])

    expect(await screen.findByRole('link', { name: 'Payment #7' })).toHaveAttribute('href', '/payments/7')
    expect(screen.getByText('Overdue')).toBeInTheDocument() // still owed after its due date (1 Dec)
    expect(screen.getByText('Balance due')).toBeInTheDocument()
    expect(screen.getByText('₹475.00')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Record payment' })).toHaveAttribute('href', '/payments/new?invoiceId=12')
    expect(screen.queryByRole('button', { name: 'Void invoice' })).not.toBeInTheDocument()
  })
})
