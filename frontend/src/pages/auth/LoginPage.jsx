import { useState } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router'
import Alert from '../../components/Alert'
import FormField, { inputClass } from '../../components/form/FormField'
import { useAuth } from '../../auth/authContext'
import AuthCard from './AuthCard'
import { authErrorMessage, validateLogin } from './authForms'

export default function LoginPage() {
  const { status, login } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [values, setValues] = useState({ email: '', password: '' })
  const [fieldErrors, setFieldErrors] = useState({})
  const [error, setError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  // Back to the page that sent them here (RequireAuth remembers it), or the dashboard.
  const destination = location.state?.from ?? '/'
  if (status === 'signedIn') return <Navigate to={destination} replace />

  const change = (event) => setValues({ ...values, [event.target.name]: event.target.value })

  async function submit(event) {
    event.preventDefault()
    const errors = validateLogin(values)
    setFieldErrors(errors)
    if (Object.keys(errors).length > 0) return

    setSubmitting(true)
    setError('')
    try {
      await login(values.email, values.password)
      navigate(destination, { replace: true })
    } catch (err) {
      setError(authErrorMessage(err))
      setValues((current) => ({ ...current, password: '' }))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <AuthCard
      title="Log in"
      footer={
        <>
          New here?{' '}
          <Link to="/signup" className="font-medium text-brand-600 hover:underline">
            Create an account
          </Link>
        </>
      }
    >
      <form onSubmit={submit} noValidate className="space-y-4">
        <FormField label="Email" htmlFor="email" error={fieldErrors.email}>
          <input id="email" name="email" type="email" autoComplete="username" value={values.email}
            onChange={change} className={inputClass} aria-invalid={fieldErrors.email ? true : undefined} />
        </FormField>
        <FormField label="Password" htmlFor="password" error={fieldErrors.password}>
          <input id="password" name="password" type="password" autoComplete="current-password"
            value={values.password} onChange={change} className={inputClass}
            aria-invalid={fieldErrors.password ? true : undefined} />
        </FormField>
        <Alert>{error}</Alert>
        <button type="submit" disabled={submitting}
          className="w-full rounded-md bg-brand-600 px-4 py-2 text-sm font-medium text-white hover:bg-brand-700 disabled:opacity-60">
          {submitting ? 'Logging in…' : 'Log in'}
        </button>
      </form>
    </AuthCard>
  )
}
