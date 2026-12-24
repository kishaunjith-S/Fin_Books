import { Building2 } from 'lucide-react'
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
    return (
      <span className="flex min-w-0 items-center gap-2 text-sm font-semibold text-slate-800">
        <Building2 aria-hidden="true" className="size-4 shrink-0 text-slate-400" />
        <span className="truncate">{user.organizationName}</span>
      </span>
    )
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
      className="input w-auto min-w-0 max-w-[45vw] py-1.5 font-medium sm:max-w-xs"
    >
      {organizations.map((organization) => (
        <option key={organization.organizationId} value={organization.organizationId}>
          {organization.name}
        </option>
      ))}
    </select>
  )
}
