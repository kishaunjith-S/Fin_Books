import apiClient from './client'

/** GET /api/vendors. Resolves to a PageResponse. Empty filters are left out of the query string. */
export async function listVendors({ search, active, page, size = 20 }) {
  const params = { page, size }
  if (search) params.search = search
  if (active !== '' && active !== undefined) params.active = active

  const response = await apiClient.get('/vendors', { params })
  return response.data
}

export async function getVendor(id) {
  const response = await apiClient.get(`/vendors/${id}`)
  return response.data
}

export async function createVendor(vendor) {
  const response = await apiClient.post('/vendors', vendor)
  return response.data
}

export async function updateVendor(id, vendor) {
  const response = await apiClient.put(`/vendors/${id}`, vendor)
  return response.data
}

export async function setVendorActive(id, active) {
  const response = await apiClient.post(`/vendors/${id}/${active ? 'activate' : 'deactivate'}`)
  return response.data
}

export async function deleteVendor(id) {
  await apiClient.delete(`/vendors/${id}`)
}
