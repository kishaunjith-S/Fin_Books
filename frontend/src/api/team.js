import apiClient from './client'

// /api/team: the member list is open to everyone in the organization; the rest is for admins.

export async function listMembers() {
  const { data } = await apiClient.get('/team/members')
  return data
}

export async function changeRole(memberId, role) {
  const { data } = await apiClient.put(`/team/members/${memberId}/role`, { role })
  return data
}

export async function removeMember(memberId) {
  await apiClient.delete(`/team/members/${memberId}`)
}

export async function listInvitations() {
  const { data } = await apiClient.get('/team/invitations')
  return data
}

/** Returns the invitation with its `token`: the only moment the link can be shown. */
export async function invite(email, role) {
  const { data } = await apiClient.post('/team/invitations', { email, role })
  return data
}

/** A new link for an open invitation; the old link stops working. */
export async function newInvitationLink(invitationId) {
  const { data } = await apiClient.post(`/team/invitations/${invitationId}/link`)
  return data
}

export async function cancelInvitation(invitationId) {
  await apiClient.delete(`/team/invitations/${invitationId}`)
}

/** The address to send to the invited person. */
export function invitationLink(token) {
  return `${window.location.origin}/invite/${token}`
}
