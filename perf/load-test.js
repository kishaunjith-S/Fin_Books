// k6 load test: many people reading Fin_Books at once (Phase 10d, ADR 017).
//
// Run against a local stack with seeded data, never the live demo:
//   docker run --rm -i --network host -e BASE_URL=http://localhost:8080 \
//     -e EMAIL=... -e PASSWORD=... grafana/k6 run - < perf/load-test.js
//
// It logs in once in setup() and shares the token: the login rate limit (10 a minute per
// address, ADR 014) would otherwise refuse the virtual users, which all come from one address.
import http from 'k6/http'
import { check, group, sleep } from 'k6'

const BASE = `${__ENV.BASE_URL || 'http://localhost:8080'}/api`

export const options = {
  scenarios: {
    readers: {
      executor: 'ramping-vus',
      stages: [
        { duration: '20s', target: 20 },   // warm up
        { duration: '60s', target: 50 },   // 50 people clicking around at once
        { duration: '20s', target: 0 },
      ],
    },
  },
  // The test fails if these are not met: what "fast enough" means for this app.
  thresholds: {
    http_req_failed: ['rate<0.01'],
    'http_req_duration{kind:list}': ['p(95)<300'],
    'http_req_duration{kind:report}': ['p(95)<800'],
  },
}

export function setup() {
  const res = http.post(`${BASE}/auth/login`, JSON.stringify({ email: __ENV.EMAIL, password: __ENV.PASSWORD }),
    { headers: { 'Content-Type': 'application/json' } })
  check(res, { 'logged in': (r) => r.status === 200 })
  const token = res.json('accessToken')
  const params = { headers: { Authorization: `Bearer ${token}` } }
  const accounts = http.get(`${BASE}/accounts`, params).json('accounts')
  const invoices = http.get(`${BASE}/invoices?page=0&size=100`, params).json('content')
  return {
    token,
    receivable: accounts.find((a) => a.name.toLowerCase().includes('receivable')).id,
    invoiceIds: invoices.map((i) => i.id),
  }
}

const FY = 'from=2026-04-01&to=2027-03-31'

export default function (data) {
  const get = (path, kind) => {
    const res = http.get(`${BASE}${path}`, { headers: { Authorization: `Bearer ${data.token}` }, tags: { kind } })
    check(res, { 'status 200': (r) => r.status === 200 })
  }
  const page = Math.floor(Math.random() * 50)

  group('lists', () => {
    get('/dashboard', 'report')
    get(`/invoices?page=${page}&size=25`, 'list')
    get(`/invoices/${data.invoiceIds[Math.floor(Math.random() * data.invoiceIds.length)]}`, 'list')
    get(`/customers?page=0&size=25&search=${String(Math.floor(Math.random() * 1500)).padStart(4, '0')}`, 'list')
    get(`/payments?page=${page}&size=25`, 'list')
    get(`/expenses?page=${page}&size=25`, 'list')
  })
  group('accounting', () => {
    get(`/accounts/${data.receivable}/ledger?${FY}&page=${page}&size=100`, 'report')
    get(`/reports/profit-and-loss?${FY}`, 'report')
    get('/reports/balance-sheet?asOf=2026-12-24', 'report')
    get('/reports/receivables-aging', 'report')
  })
  sleep(1 + Math.random() * 2)    // people read the page before the next click
}
