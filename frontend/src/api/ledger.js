import apiClient from './client'

/** GET /api/accounts: the chart of accounts with each balance as of today. */
export async function listAccounts() {
  const response = await apiClient.get('/accounts')
  return response.data
}

/** GET /api/accounts/{id}/ledger: one page of the account's lines in a period, with running balances. */
export async function getAccountLedger(id, { from, to, page = 0, size = 100 }) {
  const response = await apiClient.get(`/accounts/${id}/ledger`, { params: { from, to, page, size } })
  return response.data
}

/** POST /api/accounts: { code, name, type }. Returns the new account. */
export async function createAccount(account) {
  const response = await apiClient.post('/accounts', account)
  return response.data
}

/** PUT /api/accounts/{id}: { code, name } (the type never changes). */
export async function updateAccount(id, account) {
  const response = await apiClient.put(`/accounts/${id}`, account)
  return response.data
}

/** An inactive account cannot be used in new manual journals; its balance stays in every report. */
export async function setAccountActive(id, active) {
  await apiClient.post(`/accounts/${id}/${active ? 'activate' : 'deactivate'}`)
}

/** GET /api/journals: manual journals and their reversals, newest first (a PageResponse). */
export async function listJournals({ page = 0, size = 20 } = {}) {
  const response = await apiClient.get('/journals', { params: { page, size } })
  return response.data
}

/** GET /api/journals/{id}: any journal entry with its lines. */
export async function getJournal(id) {
  const response = await apiClient.get(`/journals/${id}`)
  return response.data
}

/** POST /api/journals: { date, description, lines: [{ accountId, debit, credit }] }. */
export async function createJournal(journal) {
  const response = await apiClient.post('/journals', journal)
  return response.data
}

/** POST /api/journals/{id}/reverse: posts the reversal (same date) and returns it. */
export async function reverseJournal(id) {
  const response = await apiClient.post(`/journals/${id}/reverse`)
  return response.data
}
