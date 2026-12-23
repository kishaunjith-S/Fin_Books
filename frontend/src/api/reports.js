import apiClient from './client'

/** GET /api/dashboard: the cards, the 12-month chart and the two short lists. */
export async function getDashboard() {
  const response = await apiClient.get('/dashboard')
  return response.data
}

/**
 * GET /api/reports/<name>. `params` is { from, to } (ISO dates, both included) for a period,
 * { asOf } for a balance on one date, or undefined for receivables aging (always today).
 */
export async function getReport(name, params) {
  const response = await apiClient.get(`/reports/${name}`, { params })
  return response.data
}
