import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router'
import { errorMessage } from '../api/errors'
import useDebouncedValue from './useDebouncedValue'

const PAGE_SIZE = 20

/**
 * Everything a searchable, paged list page needs, with the filters kept in the URL
 * (?search=acme&active=true&page=1) so a view survives a refresh and can be shared.
 *
 * fetchPage({ search, active, page, size, ...otherFilters }) must resolve to a
 * PageResponse and must be a stable function (defined at module level, e.g. listVendors).
 */
export default function usePagedList(fetchPage) {
  const [searchParams, setSearchParams] = useSearchParams()

  // The search box updates on every keystroke; the URL (and the request) only after a pause.
  const [searchInput, setSearchInput] = useState(searchParams.get('search') ?? '')
  const search = useDebouncedValue(searchInput.trim())

  // The last answer from the server, tagged with the filters it was for.
  // "Loading" is not stored: it is true whenever that answer is for different filters
  // than the ones in the URL now. The previous rows stay visible (dimmed) meanwhile.
  const [result, setResult] = useState({ key: null, data: null, error: null })

  // Change one filter in the URL. Any filter change goes back to the first page.
  function updateParam(key, value) {
    setSearchParams((previous) => {
      const next = new URLSearchParams(previous)
      if (value === '' || value === null || value === undefined) next.delete(key)
      else next.set(key, value)
      if (key !== 'page') next.delete('page')
      return next
    })
  }

  // Copy the debounced search text into the URL.
  useEffect(() => {
    if ((searchParams.get('search') ?? '') !== search) updateParam('search', search)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [search])

  // The whole query string identifies one request, e.g. "search=acme&page=1".
  const queryKey = searchParams.toString()

  // Fetch whenever the URL filters change.
  useEffect(() => {
    // "ignore" stops a slow, older response from overwriting a newer one.
    let ignore = false
    const filters = Object.fromEntries(new URLSearchParams(queryKey))

    fetchPage({ ...filters, page: Number(filters.page ?? 0), size: PAGE_SIZE })
      .then((pageResponse) => {
        if (!ignore) setResult({ key: queryKey, data: pageResponse, error: null })
      })
      .catch((err) => {
        if (!ignore) setResult((previous) => ({ ...previous, key: queryKey, error: errorMessage(err) }))
      })

    return () => {
      ignore = true
    }
  }, [queryKey, fetchPage])

  return {
    filter: (key) => searchParams.get(key) ?? '',
    updateParam,
    searchInput,
    setSearchInput,
    page: Number(searchParams.get('page') ?? 0),
    data: result.data,
    rows: result.data?.content ?? [],
    error: result.error,
    loading: result.key !== queryKey,
  }
}
