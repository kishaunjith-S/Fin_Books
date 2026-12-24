// Dates travel as ISO text, "2026-12-23" (what the backend's LocalDate and <input type="date"> use).
// They are never turned into a Date at midnight UTC and back, which can shift them by a day
// in time zones like India (UTC+5:30).

const display = new Intl.DateTimeFormat('en-IN', { day: '2-digit', month: 'short', year: 'numeric' })

/** Today's date where the user is, e.g. "2026-12-23". (en-CA happens to format as YYYY-MM-DD.) */
export function todayIso() {
  return new Date().toLocaleDateString('en-CA')
}

/** "2026-12-23" + 45 -> "2027-02-06". Done in UTC, where every day has 24 hours. */
export function addDays(isoDate, days) {
  const date = new Date(`${isoDate}T00:00:00Z`)
  date.setUTCDate(date.getUTCDate() + Number(days))
  return date.toISOString().slice(0, 10)
}

/** "2026-12-23" -> "23 Dec 2026". */
export function formatDate(isoDate) {
  if (!isoDate) return '—'
  const [year, month, day] = isoDate.split('-').map(Number)
  return display.format(new Date(year, month - 1, day))
}

const monthDisplay = new Intl.DateTimeFormat('en-IN', { month: 'short', year: 'numeric' })

/** "2026-12-01" -> "Dec 2026"; anything else (such as "Total") is returned as it is. */
export function formatMonth(isoDate) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(isoDate)) return isoDate
  const [year, month] = isoDate.split('-').map(Number)
  return monthDisplay.format(new Date(year, month - 1, 1))
}

const dateTimeDisplay = new Intl.DateTimeFormat('en-IN', {
  day: '2-digit', month: 'short', year: 'numeric', hour: 'numeric', minute: '2-digit',
})

/** "2026-12-24T05:11:00Z" -> "24 Dec 2026, 10:41 am" in the user's own time zone. */
export function formatDateTime(isoInstant) {
  if (!isoInstant) return '—'
  return dateTimeDisplay.format(new Date(isoInstant))
}
