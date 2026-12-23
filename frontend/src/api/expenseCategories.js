import apiClient from './client'

/** The whole list, by name. active: true / false for only those, or leave out for all. */
export async function listExpenseCategories(active) {
  const params = active === undefined ? {} : { active }
  const response = await apiClient.get('/expense-categories', { params })
  return response.data
}

export async function createExpenseCategory(name) {
  const response = await apiClient.post('/expense-categories', { name })
  return response.data
}

export async function renameExpenseCategory(id, name) {
  const response = await apiClient.put(`/expense-categories/${id}`, { name })
  return response.data
}

export async function setExpenseCategoryActive(id, active) {
  const response = await apiClient.post(`/expense-categories/${id}/${active ? 'activate' : 'deactivate'}`)
  return response.data
}

export async function deleteExpenseCategory(id) {
  await apiClient.delete(`/expense-categories/${id}`)
}
