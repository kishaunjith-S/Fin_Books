/** The centred card around the login and sign-up forms (no sidebar: nobody is logged in yet). */
export default function AuthCard({ title, children, footer }) {
  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 px-4 py-10 text-slate-800">
      <div className="w-full max-w-md">
        <div className="mb-6 text-center text-2xl font-semibold text-slate-900">Fin_Books</div>
        <div className="rounded-lg border border-slate-200 bg-white p-6 shadow-sm">
          <h1 className="mb-4 text-lg font-semibold">{title}</h1>
          {children}
        </div>
        {footer && <p className="mt-4 text-center text-sm text-slate-600">{footer}</p>}
      </div>
    </div>
  )
}
