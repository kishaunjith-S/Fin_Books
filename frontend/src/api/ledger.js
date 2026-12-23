import apiClient from './client'

/** GET /api/accounts: the chart of accounts with each balance as of today. */
export async function listAccounts() {
  const response = await apiClient.get('/accounts')
  return response.data
}

/** GET /api/accounts/{id}/ledger: the account's lines in a period, with running balances. */
export async function getAccountLedger(id, { from, to }) {
  const response = await apiClient.get(`/accounts/${id}/ledger`, { params: { from, to } })
  return response.data
}
