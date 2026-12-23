import { useLocation } from 'react-router'

/** Hidden element showing the current URL and navigation message, for tests to read. */
export default function LocationProbe() {
  const location = useLocation()
  return (
    <output data-testid="location" hidden>
      {location.pathname + location.search}|{location.state?.message ?? ''}
    </output>
  )
}
