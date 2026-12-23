import apiClient from './client'

/** GET /api/invoices (newest first). Resolves to a PageResponse of invoice summaries (no lines). */
export async function listInvoices({ search, status, customerId, page, size = 20 }) {
  const params = { page, size }
  if (search) params.search = search
  if (status) params.status = status
  if (customerId) params.customerId = customerId

  const response = await apiClient.get('/invoices', { params })
  return response.data
}

export async function getInvoice(id) {
  const response = await apiClient.get(`/invoices/${id}`)
  return response.data
}

export async function createInvoice(invoice) {
  const response = await apiClient.post('/invoices', invoice)
  return response.data
}

export async function updateInvoice(id, invoice) {
  const response = await apiClient.put(`/invoices/${id}`, invoice)
  return response.data
}

/**
 * POST /api/invoices/preview: the backend works out lines and totals exactly as saving
 * would, but saves nothing. `signal` lets the editor cancel a preview that is out of date.
 */
export async function previewInvoice(invoice, signal) {
  const response = await apiClient.post('/invoices/preview', invoice, { signal })
  return response.data
}

export async function issueInvoice(id) {
  const response = await apiClient.post(`/invoices/${id}/issue`)
  return response.data
}

export async function voidInvoice(id) {
  const response = await apiClient.post(`/invoices/${id}/void`)
  return response.data
}

export async function deleteInvoice(id) {
  await apiClient.delete(`/invoices/${id}`)
}
