import apiClient from './client'

/**
 * GET /api/customers. Empty filters are left out of the query string,
 * so the backend applies its own defaults.
 * Resolves to the PageResponse: { content, page, size, totalElements, totalPages }.
 */
export async function listCustomers({ search, type, active, page, size = 20 }) {
  const params = { page, size }
  if (search) params.search = search
  if (type) params.type = type
  if (active !== '' && active !== undefined) params.active = active

  const response = await apiClient.get('/customers', { params })
  return response.data
}
