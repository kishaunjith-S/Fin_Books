import { useEffect, useState } from 'react'
import { useAuth, usePermissions } from '../../auth/authContext'
import Alert from '../../components/Alert'
import { inputClass } from '../../components/form/FormField'
import { filterSelectClass, tdClass, thClass } from '../../components/list/filterClasses'
import { errorMessage } from '../../api/errors'
import {
  cancelInvitation,
  changeRole,
  invitationLink,
  invite,
  listInvitations,
  listMembers,
  newInvitationLink,
  removeMember,
} from '../../api/team'
import { ROLES, roleLabel } from '../../constants/roles'
import { formatDate } from '../../utils/dates'

const smallButton = 'rounded-md border border-slate-300 bg-white px-2.5 py-1 text-xs hover:bg-slate-50'

/** The people in this organization and their roles. Everyone can see it; admins can change it. */
export default function TeamPage() {
  const { user } = useAuth()
  const { isAdmin } = usePermissions()
  const [members, setMembers] = useState(null)
  const [invitations, setInvitations] = useState([])
  const [error, setError] = useState(null)
  const [message, setMessage] = useState(null)
  // The link just made: shown once, because the server keeps only its hash.
  const [link, setLink] = useState(null)

  // Bumped after every change, so the effect below loads both lists again.
  const [reloadKey, setReloadKey] = useState(0)

  useEffect(() => {
    let active = true
    Promise.all([listMembers(), isAdmin ? listInvitations() : Promise.resolve([])])
      .then(([loadedMembers, loadedInvitations]) => {
        if (!active) return
        setMembers(loadedMembers)
        setInvitations(loadedInvitations)
      })
      .catch((err) => active && setError(errorMessage(err)))
    return () => {
      active = false
    }
  }, [isAdmin, reloadKey])

  // Runs an action, then reloads both lists; errors (e.g. "needs at least one admin") go in the banner.
  async function run(action, successMessage) {
    setError(null)
    setMessage(null)
    try {
      const result = await action()
      if (successMessage) setMessage(successMessage)
      setReloadKey((key) => key + 1)
      return result
    } catch (err) {
      setError(errorMessage(err))
      return null
    }
  }

  async function handleRoleChange(member, role) {
    await run(() => changeRole(member.id, role), `${member.fullName} is now ${roleLabel(role).toLowerCase()}.`)
  }

  async function handleRemove(member) {
    if (!window.confirm(`Remove ${member.fullName} from this organization? They lose access at once.`)) return
    await run(() => removeMember(member.id), `${member.fullName} was removed.`)
  }

  async function showLink(invitation) {
    if (invitation) setLink({ email: invitation.email, url: invitationLink(invitation.token) })
  }

  return (
    <div className="max-w-4xl">
      <h1 className="text-2xl font-semibold">Team</h1>
      <p className="mt-1 text-sm text-slate-500">
        {ROLES.map((role) => `${role.label}: ${role.description.toLowerCase()}`).join('. ')}.
      </p>

      <Alert kind="success">{message}</Alert>
      <Alert>{error}</Alert>
      {link && <LinkBox link={link} onClose={() => setLink(null)} />}

      <table className="mt-5 w-full overflow-hidden rounded-lg border border-slate-200 bg-white text-left text-sm">
        <thead className="bg-slate-50 text-slate-500">
          <tr>
            <th className={thClass}>Name</th>
            <th className={thClass}>Email</th>
            <th className={thClass}>Role</th>
            <th className={thClass}>Joined</th>
            {isAdmin && <th className={thClass}><span className="sr-only">Actions</span></th>}
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-100">
          {members === null && !error && (
            <tr><td className={tdClass} colSpan={5}>Loading…</td></tr>
          )}
          {members?.map((member) => {
            const isMe = member.userId === user.userId
            return (
              <tr key={member.id}>
                <td className={tdClass}>
                  {member.fullName}
                  {isMe && <span className="ml-2 text-xs text-slate-400">(you)</span>}
                </td>
                <td className={tdClass}>{member.email}</td>
                <td className={tdClass}>
                  {isAdmin && !isMe ? (
                    <select
                      value={member.role}
                      onChange={(event) => handleRoleChange(member, event.target.value)}
                      aria-label={`Role of ${member.fullName}`}
                      className={filterSelectClass}
                    >
                      {ROLES.map((role) => (
                        <option key={role.value} value={role.value}>{role.label}</option>
                      ))}
                    </select>
                  ) : (
                    roleLabel(member.role)
                  )}
                </td>
                <td className={tdClass}>{formatDate(member.joinedAt.slice(0, 10))}</td>
                {isAdmin && (
                  <td className={`${tdClass} text-right`}>
                    <button
                      type="button"
                      onClick={() => handleRemove(member)}
                      className="rounded-md border border-red-200 bg-white px-2.5 py-1 text-xs text-red-700 hover:bg-red-50"
                    >
                      {isMe ? 'Leave' : 'Remove'}
                    </button>
                  </td>
                )}
              </tr>
            )
          })}
        </tbody>
      </table>

      {isAdmin && (
        <>
          <InviteForm onInvite={(email, role) => run(() => invite(email, role)).then(showLink)} />

          {invitations.length > 0 && (
            <section className="mt-6">
              <h2 className="font-medium">Open invitations</h2>
              <ul className="mt-2 divide-y divide-slate-100 rounded-lg border border-slate-200 bg-white">
                {invitations.map((invitation) => (
                  <li key={invitation.id} className="flex items-center gap-3 px-4 py-2.5 text-sm">
                    <span className="flex-1">
                      {invitation.email} · {roleLabel(invitation.role)}
                    </span>
                    <span className={invitation.expired ? 'text-red-600' : 'text-slate-500'}>
                      {invitation.expired ? 'Expired' : `Expires ${formatDate(invitation.expiresAt.slice(0, 10))}`}
                    </span>
                    <button
                      type="button"
                      onClick={() => run(() => newInvitationLink(invitation.id)).then(showLink)}
                      className={smallButton}
                    >
                      New link
                    </button>
                    <button
                      type="button"
                      onClick={() => run(() => cancelInvitation(invitation.id), `Invitation to ${invitation.email} cancelled.`)}
                      className={smallButton}
                    >
                      Cancel
                    </button>
                  </li>
                ))}
              </ul>
            </section>
          )}
        </>
      )}
    </div>
  )
}

function InviteForm({ onInvite }) {
  const [email, setEmail] = useState('')
  const [role, setRole] = useState('ACCOUNTANT')

  async function submit(event) {
    event.preventDefault()
    if (!email.trim()) return
    await onInvite(email.trim(), role)
    setEmail('')
  }

  return (
    <form onSubmit={submit} className="mt-6 rounded-lg border border-slate-200 bg-white p-5">
      <h2 className="font-medium">Invite someone</h2>
      <p className="mt-1 text-sm text-slate-500">
        You get a link to send them yourself (by email or chat). It works once, for 7 days.
      </p>
      <div className="mt-3 flex gap-2">
        <input
          type="email"
          value={email}
          onChange={(event) => setEmail(event.target.value)}
          placeholder="name@example.com"
          aria-label="Email to invite"
          className={inputClass}
        />
        <select value={role} onChange={(event) => setRole(event.target.value)} aria-label="Role for the invitation"
          className={filterSelectClass}>
          {ROLES.map((r) => (
            <option key={r.value} value={r.value}>{r.label}</option>
          ))}
        </select>
        <button type="submit" className="shrink-0 rounded-md bg-brand-600 px-4 py-2 text-sm font-medium text-white hover:bg-brand-700">
          Create link
        </button>
      </div>
    </form>
  )
}

/** The new invitation link, with a Copy button. It cannot be shown again after closing. */
function LinkBox({ link, onClose }) {
  const [copied, setCopied] = useState(false)

  async function copy() {
    try {
      await navigator.clipboard.writeText(link.url)
      setCopied(true)
    } catch {
      setCopied(false) // no clipboard access: the link stays selectable in the box
    }
  }

  return (
    <div className="mt-4 rounded-lg border border-emerald-200 bg-emerald-50 p-4 text-sm">
      <p className="font-medium text-emerald-900">Invitation link for {link.email}</p>
      <p className="mt-1 text-emerald-800">Send it to them now: it is shown only once. Anyone with it can join.</p>
      <div className="mt-2 flex gap-2">
        <input readOnly value={link.url} aria-label="Invitation link" onFocus={(e) => e.target.select()}
          className={inputClass} />
        <button type="button" onClick={copy} className={smallButton}>{copied ? 'Copied' : 'Copy'}</button>
        <button type="button" onClick={onClose} className={smallButton}>Done</button>
      </div>
    </div>
  )
}
