import { useEffect, useState } from 'react'
import apiClient from './api/client'

function App() {
  // The three things this screen can show: still checking, backend up, backend unreachable.
  const [health, setHealth] = useState(null)
  const [error, setError] = useState(null)
  const [loading, setLoading] = useState(true)

  // Runs once after the first render: ask the backend whether it is alive.
  useEffect(() => {
    apiClient
      .get('/health')
      .then((response) => setHealth(response.data))
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false))
  }, [])

  return (
    <main className="page">
      <h1>Fin_Books</h1>
      <p className="subtitle">Accounting for small businesses</p>

      <section className="card">
        <h2>Backend status</h2>

        {loading && <p>Checking…</p>}

        {health && (
          <p className="status status-up">
            {health.status} · {health.application} · checked at{' '}
            {new Date(health.timestamp).toLocaleTimeString()}
          </p>
        )}

        {error && (
          <p className="status status-down">
            Cannot reach the backend ({error}). Is Spring Boot running on port 8080?
          </p>
        )}
      </section>
    </main>
  )
}

export default App
