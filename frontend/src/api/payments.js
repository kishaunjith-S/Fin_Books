import apiClient from './client'

/** GET /api/payments (newest first). Resolves to a PageResponse of payment summaries. */
export async function listPayments({ search, customerId, mode, page, size = 20 }) {
  const params = { page, size }
  if (search) params.search = search
  if (customerId) params.customerId = customerId
  if (mode) params.mode = mode

  const response = await apiClient.get('/payments', { params })
  return response.data
}

export async function getPayment(id) {
  const response = await apiClient.get(`/payments/${id}`)
  return response.data
}

/** The payments one invoice received: [{ paymentId, paymentDate, mode, reference, amountApplied }]. */
export async function listPaymentsForInvoice(invoiceId) {
  const response = await apiClient.get(`/payments/for-invoice/${invoiceId}`)
  return response.data
}

export async function recordPayment(payment) {
  const response = await apiClient.post('/payments', payment)
  return response.data
}

export async function deletePayment(id) {
  await apiClient.delete(`/payments/${id}`)
}
