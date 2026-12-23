import { useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { getInvitation } from '../../api/auth'
import { errorMessage } from '../../api/errors'
import { useAuth } from '../../auth/authContext'
import Alert from '../../components/Alert'
import FormField, { inputClass } from '../../components/form/FormField'
import { roleLabel } from '../../constants/roles'
import AuthCard from './AuthCard'
import { MAX_PASSWORD_LENGTH, MIN_PASSWORD_LENGTH } from './authForms'

/**
 * /invite/:token, the page an invitation link opens. A new person sets their name and password;
 * someone who already has an account confirms with the password they have.
 */
export default function InvitePage() {
  const { token } = useParams()
  const { acceptInvitation } = useAuth()
  const navigate = useNavigate()
  const [invitation, setInvitation] = useState(null)
  const [loadError, setLoadError] = useState(null)
  const [values, setValues] = useState({ fullName: '', password: '', confirmPassword: '' })
  const [fieldErrors, setFieldErrors] = useState({})
  const [error, setError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  useEffect(() => {
    getInvitation(token).then(setInvitation).catch((err) => setLoadError(errorMessage(err)))
  }, [token])

  const change = (event) => setValues({ ...values, [event.target.name]: event.target.value })

  function validate() {
    const errors = {}
    if (invitation.accountExists) {
      if (!values.password) errors.password = 'must not be blank'
      return errors
    }
    if (!values.fullName.trim()) errors.fullName = 'must not be blank'
    if (values.password.length < MIN_PASSWORD_LENGTH || values.password.length > MAX_PASSWORD_LENGTH) {
      errors.password = `must be ${MIN_PASSWORD_LENGTH} to ${MAX_PASSWORD_LENGTH} characters`
    } else if (values.password.trim().toLowerCase() === invitation.email) {
      errors.password = 'must not be the same as the email'
    } else if (values.confirmPassword !== values.password) {
      errors.confirmPassword = 'does not match the password'
    }
    return errors
  }

  async function submit(event) {
    event.preventDefault()
    const errors = validate()
    setFieldErrors(errors)
    if (Object.keys(errors).length > 0) return

    setSubmitting(true)
    setError('')
    try {
      await acceptInvitation(token, {
        fullName: invitation.accountExists ? null : values.fullName.trim(),
        password: values.password,
      })
      navigate('/', { replace: true })
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setSubmitting(false)
    }
  }

  if (loadError) {
    return (
      <AuthCard title="Invitation">
        <Alert>{loadError}</Alert>
        <p className="mt-4 text-sm text-slate-600">Ask the person who invited you for a new link.</p>
        <Link to="/login" className="mt-2 inline-block text-sm font-medium text-brand-600 hover:underline">Log in</Link>
      </AuthCard>
    )
  }
  if (!invitation) return <AuthCard title="Invitation"><p className="text-sm text-slate-500">Loading…</p></AuthCard>

  const passwordProps = (name) => ({
    id: name, name, type: 'password', value: values[name], onChange: change, className: inputClass,
    'aria-invalid': fieldErrors[name] ? true : undefined,
  })

  return (
    <AuthCard title={`Join ${invitation.organizationName}`}>
      <p className="mb-4 text-sm text-slate-600">
        You are invited as <strong>{roleLabel(invitation.role).toLowerCase()}</strong>, with the email{' '}
        <strong>{invitation.email}</strong>.
        {invitation.accountExists && ' You already have an account: enter its password to join.'}
      </p>
      <form onSubmit={submit} noValidate className="space-y-4">
        {!invitation.accountExists && (
          <FormField label="Your name" htmlFor="fullName" error={fieldErrors.fullName} required>
            <input id="fullName" name="fullName" autoComplete="name" value={values.fullName} onChange={change}
              className={inputClass} aria-invalid={fieldErrors.fullName ? true : undefined} />
          </FormField>
        )}
        <FormField
          label={invitation.accountExists ? 'Your password' : 'Choose a password'}
          htmlFor="password"
          error={fieldErrors.password}
          required
          hint={invitation.accountExists ? undefined : `At least ${MIN_PASSWORD_LENGTH} characters.`}
        >
          <input {...passwordProps('password')}
            autoComplete={invitation.accountExists ? 'current-password' : 'new-password'} />
        </FormField>
        {!invitation.accountExists && (
          <FormField label="Confirm password" htmlFor="confirmPassword" error={fieldErrors.confirmPassword} required>
            <input {...passwordProps('confirmPassword')} autoComplete="new-password" />
          </FormField>
        )}
        <Alert>{error}</Alert>
        <button type="submit" disabled={submitting}
          className="w-full rounded-md bg-brand-600 px-4 py-2 text-sm font-medium text-white hover:bg-brand-700 disabled:opacity-60">
          {submitting ? 'Joining…' : `Join ${invitation.organizationName}`}
        </button>
      </form>
    </AuthCard>
  )
}
