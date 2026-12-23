import apiClient from './client'

/** GET /api/expenses (newest first). Empty filters are left out of the query string. */
export async function listExpenses({ search, categoryId, vendorId, from, to, page, size = 20 }) {
  const params = { page, size }
  if (search) params.search = search
  if (categoryId) params.categoryId = categoryId
  if (vendorId) params.vendorId = vendorId
  if (from) params.from = from
  if (to) params.to = to

  const response = await apiClient.get('/expenses', { params })
  return response.data
}

export async function getExpense(id) {
  const response = await apiClient.get(`/expenses/${id}`)
  return response.data
}

export async function createExpense(expense) {
  const response = await apiClient.post('/expenses', expense)
  return response.data
}

export async function updateExpense(id, expense) {
  const response = await apiClient.put(`/expenses/${id}`, expense)
  return response.data
}

export async function deleteExpense(id) {
  await apiClient.delete(`/expenses/${id}`)
}

/**
 * POST /api/expenses/preview: the tax and total the backend would work out for
 * { vendorId, amount, gstRate }. Saves nothing. `signal` cancels an out-of-date request.
 */
export async function previewExpenseTax(body, signal) {
  const response = await apiClient.post('/expenses/preview', body, { signal })
  return response.data
}
