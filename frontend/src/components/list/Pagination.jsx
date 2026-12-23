/** "21–40 of 57" with Previous / Next buttons. `data` is a PageResponse from the backend. */
export default function Pagination({ data, onPageChange }) {
  if (!data || data.totalElements === 0) return null

  const first = data.page * data.size + 1
  const last = data.page * data.size + data.content.length
  const buttonClass = 'rounded-md border border-slate-300 bg-white px-3 py-1.5 disabled:opacity-40'

  return (
    <div className="mt-3 flex items-center justify-between text-sm text-slate-600">
      <span>
        {first}–{last} of {data.totalElements}
      </span>
      <div className="flex gap-2">
        <button
          type="button"
          onClick={() => onPageChange(data.page - 1)}
          disabled={data.page === 0}
          className={buttonClass}
        >
          Previous
        </button>
        <button
          type="button"
          onClick={() => onPageChange(data.page + 1)}
          disabled={data.page + 1 >= data.totalPages}
          className={buttonClass}
        >
          Next
        </button>
      </div>
    </div>
  )
}
