import apiClient from './client'

/** GET /api/organization: the signed-in user's organization (name, GSTIN, state). */
export async function getOrganization() {
  const response = await apiClient.get('/organization')
  return response.data
}
