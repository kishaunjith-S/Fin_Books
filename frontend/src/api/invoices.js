import apiClient from './client'

/** GET /api/invoices (newest first). Resolves to a PageResponse of invoice summaries (no lines). */
export async function listInvoices({ search, status, customerId, unpaid, sort, page, size = 20 }) {
  const params = { page, size }
  if (search) params.search = search
  if (status) params.status = status
  if (customerId) params.customerId = customerId
  if (unpaid) params.unpaid = true // only invoices with money still owed
  if (sort) params.sort = sort // e.g. ['invoiceDate,asc', 'id,asc']

  // paramsSerializer "repeat": sort=a&sort=b, the form Spring reads (not sort[]=a&sort[]=b).
  const response = await apiClient.get('/invoices', { params, paramsSerializer: { indexes: null } })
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

/**
 * GET /api/invoices/{id}/pdf as a Blob (raw bytes; JSON parsing would corrupt them).
 * With responseType "blob" an error body is a Blob too, so it is turned back into JSON
 * here, and errorMessage() can read its "detail" as usual.
 */
export async function downloadInvoicePdf(id) {
  try {
    const response = await apiClient.get(`/invoices/${id}/pdf`, { responseType: 'blob' })
    return response.data
  } catch (err) {
    const body = err?.response?.data
    if (body instanceof Blob) {
      try {
        err.response.data = JSON.parse(await body.text())
      } catch {
        // Not JSON: keep the error as it is.
      }
    }
    throw err
  }
}
