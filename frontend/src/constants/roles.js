// The three roles (backend: com.finbooks.user.Role), with what each may do.
export const ROLES = [
  { value: 'ADMIN', label: 'Admin', description: 'Everything, including organization settings and the team' },
  { value: 'ACCOUNTANT', label: 'Accountant', description: 'Create and change records; not settings or the team' },
  { value: 'VIEWER', label: 'Viewer', description: 'Read only' },
]

export function roleLabel(value) {
  return ROLES.find((role) => role.value === value)?.label ?? value
}
