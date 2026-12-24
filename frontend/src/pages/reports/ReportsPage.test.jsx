import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { getReport } from '../../api/reports'
import { renderWithRouter } from '../../test/renderWithRouter'
import { saveFile } from '../../utils/saveFile'
import ReportsPage from './ReportsPage'

vi.mock('../../api/reports', () => ({ getReport: vi.fn() }))
vi.mock('../../utils/saveFile', () => ({ saveFile: vi.fn() }))

const profitAndLoss = {
  from: '2026-04-01', to: '2027-03-31',
  income: [{ accountId: 9, code: '4000', name: 'Sales', amount: '3935.00' }], totalIncome: '3935.00',
  expenses: [{ accountId: 12, code: '5000', name: 'Travel', amount: '1000.00' }],
  totalExpenses: '1000.00', profit: '2935.00',
}

const aging = {
  asOf: '2027-01-15',
  customers: [{ customerId: 1, customerName: 'Sharma, "& Sons"', notYetDue: '0.00', days1To30: '2000.00',
    days31To60: '0.00', days61To90: '0.00', over90: '0.00', total: '2000.00' }],
  totals: { notYetDue: '0.00', days1To30: '2000.00', days31To60: '0.00', days61To90: '0.00', over90: '0.00',
    total: '2000.00' },
}

function renderAt(url) {
  return renderWithRouter(url, [{ path: '/reports', element: <ReportsPage /> }])
}

describe('ReportsPage', () => {
  it('loads the report and period named in the URL', async () => {
    getReport.mockResolvedValue(profitAndLoss)
    renderAt('/reports?report=profit-and-loss&from=2026-04-01&to=2027-03-31')

    const table = await screen.findByRole('table')
    expect(getReport).toHaveBeenCalledWith('profit-and-loss', { from: '2026-04-01', to: '2027-03-31' })
    expect(within(table).getByText('Travel')).toBeInTheDocument()
    expect(within(table).getByText('Total income')).toBeInTheDocument()
    expect(within(table).getByText('₹2,935.00')).toBeInTheDocument()
  })

  it('a new period goes into the URL and reloads the report', async () => {
    const user = userEvent.setup()
    getReport.mockResolvedValue(profitAndLoss)
    renderAt('/reports?report=profit-and-loss&from=2026-04-01&to=2027-03-31')
    await screen.findByRole('table')

    await user.selectOptions(screen.getByLabelText('Period'), 'last-fy')
    expect(screen.getByTestId('location')).toHaveTextContent(/from=\d{4}-04-01&to=\d{4}-03-31/)
    expect(getReport).toHaveBeenLastCalledWith('profit-and-loss', expect.objectContaining({ from: expect.stringMatching(/-04-01$/) }))
  })

  it('aging needs no period and exports what the table shows as CSV', async () => {
    const user = userEvent.setup()
    getReport.mockResolvedValue(aging)
    renderAt('/reports?report=receivables-aging')

    await screen.findByRole('table')
    expect(getReport).toHaveBeenCalledWith('receivables-aging', undefined)
    expect(screen.queryByLabelText('Period')).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Export CSV' }))
    const [blob, name] = saveFile.mock.calls[0]
    expect(name).toBe('receivables-aging_2027-01-15.csv')
    const csv = await blob.text()
    expect(csv).toContain('Customer,Not yet due,1-30 days')
    expect(csv).toContain('"Sharma, ""& Sons""",0,2000,0,0,0,2000')
    expect(csv.trim().split('\r\n').at(-1)).toBe('Total,0,2000,0,0,0,2000')
  })

  it('the trial balance asks for one date and shows equal totals', async () => {
    getReport.mockResolvedValue({ asOf: '2026-12-23', totalDebit: '1180.00', totalCredit: '1180.00',
      rows: [{ accountId: 1, code: '1100', name: 'Accounts receivable', type: 'ASSET', debit: '1180.00', credit: '0.00' },
        { accountId: 2, code: '4000', name: 'Sales', type: 'INCOME', debit: '0.00', credit: '1180.00' }] })
    renderAt('/reports?report=trial-balance&asOf=2026-12-23')

    const table = await screen.findByRole('table')
    expect(getReport).toHaveBeenCalledWith('trial-balance', { asOf: '2026-12-23' })
    expect(screen.getByLabelText('As of')).toHaveValue('2026-12-23')
    expect(screen.queryByLabelText('Period')).not.toBeInTheDocument()
    expect(within(table).getAllByText('₹1,180.00')).toHaveLength(4)
  })

  it('the balance sheet shows profit to date in equity and equal totals', async () => {
    getReport.mockResolvedValue({ asOf: '2026-12-23',
      assets: [{ accountId: 1, code: '1010', name: 'Bank', amount: '55500.00' }], totalAssets: '55500.00',
      liabilities: [], totalLiabilities: '0.00',
      equity: [{ accountId: 3, code: '3000', name: 'Owner’s capital', amount: '55000.00' }],
      profitToDate: '500.00', totalEquity: '55500.00', totalLiabilitiesAndEquity: '55500.00' })
    renderAt('/reports?report=balance-sheet&asOf=2026-12-23')

    const table = await screen.findByRole('table')
    expect(getReport).toHaveBeenCalledWith('balance-sheet', { asOf: '2026-12-23' })
    expect(within(table).getByText('Profit to date')).toBeInTheDocument()
    expect(within(table).getByText('Total liabilities and equity')).toBeInTheDocument()
    expect(within(table).getAllByText('₹55,500.00')).toHaveLength(4)
  })

  it('shows the backend’s message for a bad period', async () => {
    getReport.mockRejectedValue({ response: { status: 400, data: { detail: 'A report can cover at most 5 years' } } })
    renderAt('/reports?report=gst-summary&from=2015-04-01&to=2027-03-31')
    expect(await screen.findByRole('alert')).toHaveTextContent('at most 5 years')
  })
})
