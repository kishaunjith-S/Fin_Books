import apiClient from './client'

/** GET /api/dashboard: the cards, the 12-month chart and the two short lists. */
export async function getDashboard() {
  const response = await apiClient.get('/dashboard')
  return response.data
}

/**
 * GET /api/reports/<name>. `period` is { from, to } as ISO dates (both included); the
 * receivables-aging report ignores it (it is always as of today).
 */
export async function getReport(name, period) {
  const params = period ? { from: period.from, to: period.to } : undefined
  const response = await apiClient.get(`/reports/${name}`, { params })
  return response.data
}
