const STYLES = {
  error: 'bg-red-50 text-red-700',
  success: 'bg-emerald-50 text-emerald-800',
}

/** A coloured message banner. Errors are announced by screen readers immediately (role="alert"). */
export default function Alert({ kind = 'error', children }) {
  if (!children) return null
  return (
    <p role={kind === 'error' ? 'alert' : 'status'} className={`mt-4 rounded-md px-4 py-3 text-sm ${STYLES[kind]}`}>
      {children}
    </p>
  )
}
