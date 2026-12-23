import apiClient from './client'

/** GET /api/items. Resolves to a PageResponse. Empty filters are left out of the query string. */
export async function listItems({ search, type, active, page, size = 20 }) {
  const params = { page, size }
  if (search) params.search = search
  if (type) params.type = type
  if (active !== '' && active !== undefined) params.active = active

  const response = await apiClient.get('/items', { params })
  return response.data
}

export async function getItem(id) {
  const response = await apiClient.get(`/items/${id}`)
  return response.data
}

export async function createItem(item) {
  const response = await apiClient.post('/items', item)
  return response.data
}

export async function updateItem(id, item) {
  const response = await apiClient.put(`/items/${id}`, item)
  return response.data
}

export async function setItemActive(id, active) {
  const response = await apiClient.post(`/items/${id}/${active ? 'activate' : 'deactivate'}`)
  return response.data
}

export async function deleteItem(id) {
  await apiClient.delete(`/items/${id}`)
}
