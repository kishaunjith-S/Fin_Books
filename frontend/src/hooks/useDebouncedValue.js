import { useEffect, useState } from 'react'

/**
 * Returns `value`, but only after it has stopped changing for `delayMs`.
 * Used for search boxes: one request after the user pauses, not one per keystroke.
 */
export default function useDebouncedValue(value, delayMs = 300) {
  const [debounced, setDebounced] = useState(value)

  useEffect(() => {
    const timer = setTimeout(() => setDebounced(value), delayMs)
    // If value changes again before the timer fires, cancel the old timer.
    return () => clearTimeout(timer)
  }, [value, delayMs])

  return debounced
}
