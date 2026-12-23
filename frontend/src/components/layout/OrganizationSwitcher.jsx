import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router'
import { listMyOrganizations } from '../../api/auth'
import { useAuth } from '../../auth/authContext'

/**
 * The current organization's name; a dropdown instead when the user belongs to several.
 * Switching gets new tokens for the other organization and goes to its dashboard (the page
 * open now may show a record that exists only in the organization being left).
 */
export default function OrganizationSwitcher() {
  const { user, switchOrganization } = useAuth()
  const navigate = useNavigate()
  const [organizations, setOrganizations] = useState([])
  const [switching, setSwitching] = useState(false)

  useEffect(() => {
    // A failure only means no dropdown; the name still shows.
    listMyOrganizations().then(setOrganizations).catch(() => setOrganizations([]))
  }, [user.organizationId])

  if (organizations.length < 2) {
    return <span className="text-sm font-medium text-slate-700">{user.organizationName}</span>
  }

  async function handleChange(event) {
    setSwitching(true)
    try {
      await switchOrganization(Number(event.target.value))
      navigate('/', { replace: true })
    } finally {
      setSwitching(false)
    }
  }

  return (
    <select
      value={user.organizationId}
      onChange={handleChange}
      disabled={switching}
      aria-label="Organization"
      className="rounded-md border border-slate-300 bg-white px-2 py-1 text-sm font-medium text-slate-700"
    >
      {organizations.map((organization) => (
        <option key={organization.organizationId} value={organization.organizationId}>
          {organization.name}
        </option>
      ))}
    </select>
  )
}
