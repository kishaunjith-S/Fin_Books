import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createJournal, getJournal, listAccounts, reverseJournal } from '../../api/ledger'
import { renderWithRouter } from '../../test/renderWithRouter'
import { withAuth } from '../../test/withAuth'
import JournalFormPage from './JournalFormPage'
import JournalPage from './JournalPage'

vi.mock('../../api/ledger', () => ({
  listAccounts: vi.fn(), createJournal: vi.fn(), getJournal: vi.fn(), reverseJournal: vi.fn(),
}))

const account = (id, code, name, type, extra = {}) => ({ id, code, name, type, systemKey: null,
  expenseCategoryId: null, active: true, debits: '0.00', credits: '0.00', balance: '0.00', ...extra })

const accounts = [
  account(1, '1000', 'Cash', 'ASSET', { systemKey: 'CASH' }),
  account(2, '1010', 'Bank', 'ASSET', { systemKey: 'BANK' }),
  account(3, '1100', 'Accounts receivable', 'ASSET', { systemKey: 'RECEIVABLE' }),
  account(4, '3000', 'Owner’s capital', 'EQUITY', { systemKey: 'OWNER_CAPITAL' }),
  account(5, '2500', 'Old loan', 'LIABILITY', { active: false }),
]

const journal = {
  id: 40, date: '2026-12-01', kind: 'MANUAL', sourceId: null, description: 'Opening balances',
  reversesEntryId: null, reversedByEntryId: null, createdAt: '2026-12-01T05:00:00Z',
  lines: [
    { accountId: 2, accountCode: '1010', accountName: 'Bank', accountType: 'ASSET', debit: '5000.00', credit: '0.00' },
    { accountId: 4, accountCode: '3000', accountName: 'Owner’s capital', accountType: 'EQUITY', debit: '0.00', credit: '5000.00' },
  ],
  totalDebit: '5000.00', totalCredit: '5000.00',
}

const routes = [
  { path: '/journals/new', element: <JournalFormPage /> },
  { path: '/journals/:id', element: <JournalPage /> },
]

beforeEach(() => {
  listAccounts.mockResolvedValue({ asOf: '2026-12-23', accounts })
})

describe('JournalFormPage', () => {
  it('offers only usable accounts and posts once debits equal credits', async () => {
    const user = userEvent.setup()
    createJournal.mockResolvedValue(journal)
    getJournal.mockResolvedValue(journal)
    renderWithRouter('/journals/new', routes)

    const first = await screen.findByLabelText('Account, line 1')
    await within(first).findByRole('option', { name: '1010 Bank' })
    expect(within(first).queryByRole('option', { name: /Accounts receivable/ })).not.toBeInTheDocument()
    expect(within(first).queryByRole('option', { name: /Old loan/ })).not.toBeInTheDocument()

    await user.type(screen.getByLabelText(/^Description/), 'Opening balances')
    await user.selectOptions(first, '2')
    await user.type(screen.getByLabelText('Debit, line 1'), '5000')
    await user.selectOptions(screen.getByLabelText('Account, line 2'), '4')
    await user.type(screen.getByLabelText('Credit, line 2'), '4999.99')

    const post = screen.getByRole('button', { name: 'Post journal' })
    expect(screen.getByRole('status')).toHaveTextContent('Difference: ₹0.01 more debit.')
    expect(post).toBeDisabled()

    await user.clear(screen.getByLabelText('Credit, line 2'))
    await user.type(screen.getByLabelText('Credit, line 2'), '5000')
    expect(screen.getByRole('status')).toHaveTextContent('Debits equal credits.')
    expect(screen.getByTestId('total-debit')).toHaveTextContent('₹5,000.00')
    await user.click(post)

    expect(createJournal).toHaveBeenCalledWith({
      date: expect.stringMatching(/^\d{4}-\d{2}-\d{2}$/),
      description: 'Opening balances',
      lines: [{ accountId: 2, debit: '5000', credit: null }, { accountId: 4, debit: null, credit: '5000' }],
    })
    expect(await screen.findByText('Journal posted.')).toBeInTheDocument()
    expect(screen.getByTestId('location')).toHaveTextContent('/journals/40')
  })

  it('a line holds a debit or a credit: typing one clears the other', async () => {
    const user = userEvent.setup()
    renderWithRouter('/journals/new', routes)
    await user.type(await screen.findByLabelText('Debit, line 1'), '100')
    await user.type(screen.getByLabelText('Credit, line 1'), '50')
    expect(screen.getByLabelText('Debit, line 1')).toHaveValue('')
    expect(screen.getByLabelText('Credit, line 1')).toHaveValue('50')
  })
})

describe('JournalPage', () => {
  it('shows the lines and reverses a manual journal', async () => {
    const user = userEvent.setup()
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const reversal = { ...journal, id: 41, kind: 'MANUAL_REVERSED', description: 'Reversed: Opening balances',
      reversesEntryId: 40 }
    getJournal.mockImplementation((id) => Promise.resolve(String(id) === '41' ? reversal : journal))
    reverseJournal.mockResolvedValue(reversal)
    renderWithRouter('/journals/40', routes)

    expect(await screen.findByRole('heading', { name: 'Opening balances' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '1010 Bank' })).toHaveAttribute('href', '/accounts/2')
    await user.click(screen.getByRole('button', { name: 'Reverse this journal' }))

    expect(reverseJournal).toHaveBeenCalledWith('40')
    expect(await screen.findByRole('heading', { name: 'Reversed: Opening balances' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'entry 40' })).toHaveAttribute('href', '/journals/40')
    expect(screen.queryByRole('button', { name: 'Reverse this journal' })).not.toBeInTheDocument()
  })

  it('viewers see no reverse button', async () => {
    getJournal.mockResolvedValue(journal)
    const { element } = withAuth(<JournalPage />, { role: 'VIEWER' })
    renderWithRouter('/journals/40', [{ path: '/journals/:id', element }])
    await screen.findByRole('heading', { name: 'Opening balances' })
    expect(screen.queryByRole('button', { name: 'Reverse this journal' })).not.toBeInTheDocument()
  })
})
