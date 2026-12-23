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

export async function getCustomer(id) {
  const response = await apiClient.get(`/customers/${id}`)
  return response.data
}

export async function createCustomer(customer) {
  const response = await apiClient.post('/customers', customer)
  return response.data
}

export async function updateCustomer(id, customer) {
  const response = await apiClient.put(`/customers/${id}`, customer)
  return response.data
}

export async function setCustomerActive(id, active) {
  const response = await apiClient.post(`/customers/${id}/${active ? 'activate' : 'deactivate'}`)
  return response.data
}

export async function deleteCustomer(id) {
  await apiClient.delete(`/customers/${id}`)
}
