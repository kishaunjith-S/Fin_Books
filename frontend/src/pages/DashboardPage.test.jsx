import { render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { getDashboard } from '../api/reports'
import { chartRows } from './dashboard/chartRows'
import DashboardPage from './DashboardPage'

vi.mock('../api/reports', () => ({ getDashboard: vi.fn() }))

const months = Array.from({ length: 12 }, (_, i) => ({
  month: `${i < 11 ? 2026 : 2027}-${String(i < 11 ? i + 2 : 1).padStart(2, '0')}-01`,
  sales: i === 11 ? '1015.00' : '0.00', expenses: i === 11 ? '400.00' : '0.00', received: '0.00',
}))

const dashboard = {
  today: '2027-01-15', financialYearStart: '2026-04-01',
  receivables: '3665.00', overdue: '2480.00', overdueCount: 1,
  salesThisMonth: '1015.00', receivedThisMonth: '360.00', expensesThisMonth: '400.00',
  profitThisFinancialYear: '2535.00', lastTwelveMonths: months,
  overdueInvoices: [{ id: 7, invoiceNumber: 'INV-0007', customerName: 'Acme', dueDate: '2026-12-16',
    daysOverdue: 30, balanceDue: '2000.00' }],
  recentPayments: [],
}

describe('DashboardPage', () => {
  it('shows the cards, the overdue list and an empty payments list', async () => {
    getDashboard.mockResolvedValue(dashboard)
    render(<MemoryRouter><DashboardPage /></MemoryRouter>)

    const receivables = (await screen.findByText('Receivables')).parentElement
    expect(within(receivables).getByText('₹3,665.00')).toBeInTheDocument()
    expect(screen.getByText('1 invoice past due')).toBeInTheDocument()
    expect(screen.getByText('Profit FY 2026-27')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'INV-0007' })).toHaveAttribute('href', '/invoices/7')
    expect(screen.getByText(/30 days late/)).toBeInTheDocument()
    expect(screen.getByText('No payments yet.')).toBeInTheDocument()
  })

  it('shows the error when the dashboard cannot load', async () => {
    getDashboard.mockRejectedValue({ response: { status: 500, data: { detail: 'Something broke' } } })
    render(<MemoryRouter><DashboardPage /></MemoryRouter>)
    expect(await screen.findByRole('alert')).toHaveTextContent('Something broke')
  })

  it('turns the months into chart rows with readable labels and numbers', () => {
    const rows = chartRows(months)
    expect(rows).toHaveLength(12)
    expect(rows[0].label).toBe('Feb 2026')
    expect(rows.at(-1)).toEqual({ label: 'Jan 2027', sales: 1015, expenses: 400 })
  })
})
