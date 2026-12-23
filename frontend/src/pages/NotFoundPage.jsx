import { Link } from 'react-router'

export default function NotFoundPage() {
  return (
    <div>
      <h1 className="text-2xl font-semibold">Page not found</h1>
      <p className="mt-2 text-sm text-slate-500">
        There is nothing at this address.{' '}
        <Link to="/" className="text-brand-600 hover:underline">
          Go to the dashboard
        </Link>
      </p>
    </div>
  )
}
