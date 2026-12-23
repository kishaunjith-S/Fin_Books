import { useState } from 'react'
import { Link, Navigate, useNavigate } from 'react-router'
import Alert from '../../components/Alert'
import FormField, { inputClass } from '../../components/form/FormField'
import StateSelect from '../../components/form/StateSelect'
import { useAuth } from '../../auth/authContext'
import AuthCard from './AuthCard'
import { MIN_PASSWORD_LENGTH, authErrorMessage, emptySignup, toSignupRequest, validateSignup } from './authForms'

/** Creates a new organization and its first user, who becomes its admin. */
export default function SignupPage() {
  const { status, signup } = useAuth()
  const navigate = useNavigate()
  const [values, setValues] = useState(emptySignup)
  const [fieldErrors, setFieldErrors] = useState({})
  const [error, setError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  if (status === 'signedIn') return <Navigate to="/" replace />

  const change = (event) => setValues({ ...values, [event.target.name]: event.target.value })

  // The props every input needs: value, onChange, and its error wiring for screen readers.
  const bind = (name) => ({
    id: name,
    name,
    value: values[name],
    onChange: change,
    'aria-invalid': fieldErrors[name] ? true : undefined,
    'aria-describedby': fieldErrors[name] ? `${name}-error` : undefined,
  })

  async function submit(event) {
    event.preventDefault()
    const errors = validateSignup(values)
    setFieldErrors(errors)
    if (Object.keys(errors).length > 0) return

    setSubmitting(true)
    setError('')
    try {
      await signup(toSignupRequest(values))
      navigate('/', { replace: true })
    } catch (err) {
      setFieldErrors(err?.response?.data?.fieldErrors ?? {})
      setError(authErrorMessage(err))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <AuthCard
      title="Create your organization"
      footer={
        <>
          Already have an account?{' '}
          <Link to="/login" className="font-medium text-brand-600 hover:underline">
            Log in
          </Link>
        </>
      }
    >
      <form onSubmit={submit} noValidate className="space-y-4">
        <FormField label="Business name" htmlFor="organizationName" error={fieldErrors.organizationName} required>
          <input {...bind('organizationName')} autoComplete="organization" className={inputClass} />
        </FormField>
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <FormField label="State" htmlFor="stateCode" error={fieldErrors.stateCode} required>
            <StateSelect {...bind('stateCode')} />
          </FormField>
          <FormField label="GSTIN" htmlFor="gstin" error={fieldErrors.gstin} hint="Leave empty if not registered">
            <input {...bind('gstin')} className={inputClass} />
          </FormField>
        </div>

        <hr className="border-slate-200" />

        <FormField label="Your name" htmlFor="fullName" error={fieldErrors.fullName} required>
          <input {...bind('fullName')} autoComplete="name" className={inputClass} />
        </FormField>
        <FormField label="Email" htmlFor="email" error={fieldErrors.email} required>
          <input {...bind('email')} type="email" autoComplete="username" className={inputClass} />
        </FormField>
        <FormField label="Password" htmlFor="password" error={fieldErrors.password} required
          hint={`At least ${MIN_PASSWORD_LENGTH} characters. A few unrelated words work well.`}>
          <input {...bind('password')} type="password" autoComplete="new-password" className={inputClass} />
        </FormField>
        <FormField label="Confirm password" htmlFor="confirmPassword" error={fieldErrors.confirmPassword} required>
          <input {...bind('confirmPassword')} type="password" autoComplete="new-password" className={inputClass} />
        </FormField>

        <Alert>{error}</Alert>
        <button type="submit" disabled={submitting}
          className="w-full rounded-md bg-brand-600 px-4 py-2 text-sm font-medium text-white hover:bg-brand-700 disabled:opacity-60">
          {submitting ? 'Creating…' : 'Create account'}
        </button>
      </form>
    </AuthCard>
  )
}
