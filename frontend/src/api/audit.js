import apiClient from './client'

/** GET /api/audit-events: who changed what, newest first (admins only). */
export async function listAuditEvents({ page = 0, size = 50 } = {}) {
  const response = await apiClient.get('/audit-events', { params: { page, size } })
  return response.data
}
