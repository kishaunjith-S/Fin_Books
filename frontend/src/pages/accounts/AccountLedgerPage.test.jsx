import { screen, within } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import userEvent from '@testing-library/user-event'
import { createAccount, getAccountLedger, listAccounts, setAccountActive } from '../../api/ledger'
import { renderWithRouter } from '../../test/renderWithRouter'
import AccountLedgerPage from './AccountLedgerPage'
import AccountsPage from './AccountsPage'

vi.mock('../../api/ledger', () => ({
  listAccounts: vi.fn(), getAccountLedger: vi.fn(), createAccount: vi.fn(), updateAccount: vi.fn(),
  setAccountActive: vi.fn(),
}))

const receivable = { id: 3, code: '1100', name: 'Accounts receivable', type: 'ASSET', systemKey: 'RECEIVABLE',
  active: true, debits: '1180.00', credits: '400.00', balance: '780.00' }

describe('AccountsPage', () => {
  it('lists accounts under their type, each linking to its ledger', async () => {
    listAccounts.mockResolvedValue({ asOf: '2026-12-23', accounts: [receivable,
      { id: 9, code: '4000', name: 'Sales', type: 'INCOME', systemKey: 'SALES', active: true,
        debits: '0.00', credits: '1000.00', balance: '1000.00' }] })
    renderWithRouter('/accounts', [{ path: '/accounts', element: <AccountsPage /> }])

    const assets = (await screen.findByRole('heading', { name: 'Assets' })).parentElement
    expect(within(assets).getByRole('link', { name: 'Accounts receivable' })).toHaveAttribute('href', '/accounts/3')
    expect(within(assets).getByText('₹780.00')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Income' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Liabilities' })).not.toBeInTheDocument()
    // The app's own accounts cannot be edited by hand.
    expect(screen.queryByRole('button', { name: 'Edit Accounts receivable' })).not.toBeInTheDocument()
  })

  it('adds an account, and edits or deactivates only the accounts people added', async () => {
    const user = userEvent.setup()
    const loan = { id: 21, code: '2500', name: 'Bank loan', type: 'LIABILITY', systemKey: null,
      expenseCategoryId: null, active: true, debits: '0.00', credits: '0.00', balance: '0.00' }
    listAccounts.mockResolvedValueOnce({ asOf: '2026-12-23', accounts: [receivable] })
      .mockResolvedValue({ asOf: '2026-12-23', accounts: [receivable, loan] })
    createAccount.mockResolvedValue(loan)
    setAccountActive.mockResolvedValue()
    renderWithRouter('/accounts', [{ path: '/accounts', element: <AccountsPage /> }])

    await user.type(await screen.findByLabelText('Code'), '2500')
    await user.type(screen.getByLabelText('Account name'), '  Bank loan ')
    await user.selectOptions(screen.getByLabelText('Type'), 'LIABILITY')
    await user.click(screen.getByRole('button', { name: 'Add account' }))

    expect(createAccount).toHaveBeenCalledWith({ code: '2500', name: 'Bank loan', type: 'LIABILITY' })
    expect(await screen.findByText('Added 2500 Bank loan.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Deactivate' }))
    expect(setAccountActive).toHaveBeenCalledWith(21, false)
    expect(screen.getByRole('button', { name: 'Edit Bank loan' })).toBeInTheDocument()
  })
})

describe('AccountLedgerPage', () => {
  it('shows the opening balance, each line with its running balance and links to its record', async () => {
    getAccountLedger.mockResolvedValue({
      account: receivable, from: '2026-12-05', to: '2026-12-31', openingBalance: '1180.00', pageOpeningBalance: '1180.00',
      closingBalance: '780.00', page: 0, size: 100, totalLines: 2, totalPages: 1,
      lines: [
        { entryId: 2, date: '2026-12-05', kind: 'PAYMENT_RECEIVED', sourceId: 7, description: 'Payment from Acme',
          reversed: false, debit: '0.00', credit: '400.00', balance: '780.00' },
        { entryId: 3, date: '2026-12-06', kind: 'EXPENSE_RECORDED', sourceId: 8, description: 'Expense: Rent',
          reversed: true, debit: '0.00', credit: '1.00', balance: '779.00' },
      ],
    })
    renderWithRouter('/accounts/3?from=2026-12-05&to=2026-12-31',
      [{ path: '/accounts/:id', element: <AccountLedgerPage /> }])

    expect(await screen.findByRole('heading', { name: '1100 Accounts receivable' })).toBeInTheDocument()
    expect(getAccountLedger).toHaveBeenCalledWith('3', { from: '2026-12-05', to: '2026-12-31', page: 0 })
    const opening = screen.getByText('Opening balance').closest('tr')
    expect(within(opening).getByText('₹1,180.00')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Payment from Acme' })).toHaveAttribute('href', '/payments/7')
    // A reversed expense no longer exists: no link, marked "reversed".
    expect(screen.queryByRole('link', { name: 'Expense: Rent' })).not.toBeInTheDocument()
    expect(screen.getByText('reversed')).toBeInTheDocument()
    expect(screen.getByText('Closing balance').closest('tr')).toHaveTextContent('₹780.00')
  })

  it('pages a long ledger: brought forward and carried forward instead of opening and closing', async () => {
    const line = (entryId, balance) => ({ entryId, date: '2026-12-10', kind: 'MANUAL', sourceId: null,
      description: `Entry ${entryId}`, reversed: false, debit: '10.00', credit: '0.00', balance })
    getAccountLedger.mockResolvedValue({
      account: receivable, from: '2026-12-01', to: '2026-12-31', openingBalance: '0.00', pageOpeningBalance: '20.00',
      closingBalance: '50.00', page: 1, size: 2, totalLines: 5, totalPages: 3,
      lines: [line(3, '30.00'), line(4, '40.00')],
    })
    const user = userEvent.setup()
    renderWithRouter('/accounts/3?from=2026-12-01&to=2026-12-31&page=1',
      [{ path: '/accounts/:id', element: <AccountLedgerPage /> }])

    expect(await screen.findByText('Brought forward')).toBeInTheDocument()
    expect(screen.getByText('Brought forward').closest('tr')).toHaveTextContent('₹20.00')
    expect(screen.getByText('Carried forward').closest('tr')).toHaveTextContent('₹40.00')
    expect(screen.queryByText('Closing balance')).not.toBeInTheDocument()
    expect(screen.getByText('3–4 of 5')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Next' }))
    expect(getAccountLedger).toHaveBeenLastCalledWith('3', { from: '2026-12-01', to: '2026-12-31', page: 2 })
  })
})
