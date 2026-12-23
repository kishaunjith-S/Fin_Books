import { useEffect, useState } from 'react'
import apiClient from '../api/client'

// Placeholder dashboard until Phase 8. For now it shows whether the backend is reachable.
export default function DashboardPage() {
  const [health, setHealth] = useState(null)
  const [error, setError] = useState(null)

  useEffect(() => {
    apiClient
      .get('/health')
      .then((response) => setHealth(response.data))
      .catch((err) => setError(err.message))
  }, [])

  return (
    <div>
      <h1 className="text-2xl font-semibold">Dashboard</h1>
      <p className="mt-1 text-sm text-slate-500">Charts and totals arrive in Phase 8.</p>

      <section className="mt-6 max-w-md rounded-lg border border-slate-200 bg-white p-5">
        <h2 className="font-medium">Backend status</h2>
        {!health && !error && <p className="mt-2 text-sm text-slate-500">Checking…</p>}
        {health && (
          <p className="mt-2 text-sm font-medium text-emerald-700">
            {health.status} · {health.application} · checked at{' '}
            {new Date(health.timestamp).toLocaleTimeString()}
          </p>
        )}
        {error && (
          <p className="mt-2 text-sm font-medium text-red-700">
            Cannot reach the backend ({error}). Is Spring Boot running on port 8080?
          </p>
        )}
      </section>
    </div>
  )
}
