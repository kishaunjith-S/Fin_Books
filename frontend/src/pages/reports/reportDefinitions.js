// Each report is described once, as a table: the screen and the CSV export both read it,
// so what you see and what you download cannot disagree.
//
// table(data) returns { columns, rows, totals }:
//   columns: [{ label, kind }] where kind is 'text', 'money', 'number' or 'month'
//   rows / totals: arrays of raw values (numbers stay numbers; the screen formats them)

const money = (label) => ({ label, kind: 'money' })
const text = (label) => ({ label, kind: 'text' })

export const REPORTS = [
  {
    key: 'profit-and-loss',
    title: 'Profit and loss',
    description: 'Sales on issued invoices and expenses by category, before GST.',
    needsPeriod: true,
    table: (data) => ({
      columns: [text('Line'), money('Amount')],
      rows: [
        ['Sales', Number(data.sales)],
        ...data.expenses.map((e) => [`Expense: ${e.name}`, -Number(e.amount)]),
      ],
      totals: [
        ['Total expenses', -Number(data.totalExpenses)],
        ['Profit', Number(data.profit)],
      ],
    }),
  },
  {
    key: 'receivables-aging',
    title: 'Receivables aging',
    description: 'What each customer owes today, by how many days it is past due.',
    needsPeriod: false,
    table: (data) => {
      const row = (r, name) => [name, ...['notYetDue', 'days1To30', 'days31To60', 'days61To90', 'over90', 'total']
        .map((field) => Number(r[field]))]
      return {
        columns: [text('Customer'), money('Not yet due'), money('1-30 days'), money('31-60 days'),
          money('61-90 days'), money('Over 90 days'), money('Total')],
        rows: data.customers.map((c) => row(c, c.customerName)),
        totals: [row(data.totals, 'Total')],
      }
    },
  },
  {
    key: 'sales-by-customer',
    title: 'Sales by customer',
    description: 'Issued invoices in the period, per customer.',
    needsPeriod: true,
    table: (data) => {
      const row = (r, name) => [name, r.invoiceCount, Number(r.sales), Number(r.tax), Number(r.total)]
      return {
        columns: [text('Customer'), { label: 'Invoices', kind: 'number' }, money('Sales (before GST)'),
          money('GST'), money('Total')],
        rows: data.customers.map((c) => row(c, c.customerName)),
        totals: [row(data.totals, 'Total')],
      }
    },
  },
  {
    key: 'sales-by-item',
    title: 'Sales by item',
    description: 'Invoice lines in the period, per item. Lines typed without an item are grouped by name.',
    needsPeriod: true,
    table: (data) => ({
      columns: [text('Item'), { label: 'Quantity', kind: 'number' }, money('Sales (before GST)')],
      rows: data.items.map((i) => [i.name, Number(i.quantity), Number(i.sales)]),
      totals: [['Total', null, Number(data.totalSales)]],
    }),
  },
  {
    key: 'gst-summary',
    title: 'GST summary',
    description: 'GST charged on invoices against GST paid on expenses, by month. '
      + 'Net above zero is tax to pay. A summary only, not a return ready to file.',
    needsPeriod: true,
    table: (data) => {
      const row = (m, first) => [first, ...['outputCgst', 'outputSgst', 'outputIgst', 'outputTotal',
        'inputTotal', 'net'].map((field) => Number(m[field]))]
      return {
        columns: [{ label: 'Month', kind: 'month' }, money('CGST charged'), money('SGST charged'),
          money('IGST charged'), money('Total charged'), money('Total paid'), money('Net')],
        rows: data.months.map((m) => row(m, m.month)),
        totals: [row(data.totals, 'Total')],
      }
    },
  },
]

export function findReport(key) {
  return REPORTS.find((report) => report.key === key) ?? REPORTS[0]
}
