import { useEffect, useState } from 'react'
import { usePermissions } from '../../auth/authContext'
import { Link } from 'react-router'
import { errorMessage } from '../../api/errors'
import {
  createExpenseCategory,
  deleteExpenseCategory,
  listExpenseCategories,
  renameExpenseCategory,
  setExpenseCategoryActive,
} from '../../api/expenseCategories'
import Alert from '../../components/Alert'
import { inputClass } from '../../components/form/FormField'
import StatusBadge from '../../components/StatusBadge'

const buttonClass = 'rounded-md border border-slate-300 bg-white px-2.5 py-1 text-xs hover:bg-slate-50'

/** /expenses/categories: add, rename, deactivate and delete expense categories. */
export default function ExpenseCategoriesPage() {
  const { canEdit } = usePermissions()
  const [categories, setCategories] = useState(null)
  const [error, setError] = useState(null)
  const [message, setMessage] = useState(null)
  const [newName, setNewName] = useState('')
  // The category being renamed: { id, name } or null.
  const [editing, setEditing] = useState(null)

  useEffect(() => {
    let ignore = false
    listExpenseCategories()
      .then((loaded) => {
        if (!ignore) setCategories(loaded)
      })
      .catch((err) => {
        if (!ignore) setError(errorMessage(err))
      })
    return () => {
      ignore = true
    }
  }, [])

  const byName = (list) => [...list].sort((a, b) => a.name.localeCompare(b.name))

  /** Runs one change, then puts the returned category in the list (or removes it). */
  async function run(action, done) {
    setError(null)
    setMessage(null)
    try {
      done(await action())
    } catch (err) {
      setError(errorMessage(err))
    }
  }

  function handleAdd(event) {
    event.preventDefault()
    const name = newName.trim()
    if (!name) return
    run(() => createExpenseCategory(name), (created) => {
      setCategories((previous) => byName([...previous, created]))
      setNewName('')
      setMessage(`Added "${created.name}".`)
    })
  }

  function handleRename(event) {
    event.preventDefault()
    const name = editing.name.trim()
    if (!name) return
    run(() => renameExpenseCategory(editing.id, name), (renamed) => {
      setCategories((previous) => byName(previous.map((c) => (c.id === renamed.id ? renamed : c))))
      setEditing(null)
    })
  }

  function toggle(category) {
    run(() => setExpenseCategoryActive(category.id, !category.active), (changed) =>
      setCategories((previous) => previous.map((c) => (c.id === changed.id ? changed : c))))
  }

  function remove(category) {
    if (!window.confirm(`Delete the category "${category.name}"? This cannot be undone.`)) return
    run(() => deleteExpenseCategory(category.id), () => {
      setCategories((previous) => previous.filter((c) => c.id !== category.id))
      setMessage(`Deleted "${category.name}".`)
    })
  }

  return (
    <div className="max-w-2xl">
      <Link to="/expenses" className="text-sm text-brand-600 hover:underline">
        ← Expenses
      </Link>
      <h1 className="mt-2 text-2xl font-semibold">Expense categories</h1>
      <p className="mt-1 text-sm text-slate-500">
        A category with expenses cannot be deleted; mark it inactive to stop offering it.
      </p>

      <Alert kind="success">{message}</Alert>
      <Alert>{error}</Alert>

      {canEdit && (
      <form onSubmit={handleAdd} className="mt-5 flex gap-2">
        <input
          value={newName}
          onChange={(event) => setNewName(event.target.value)}
          maxLength={60}
          placeholder="New category, e.g. Fuel"
          aria-label="New category name"
          className={inputClass}
        />
        <button
          type="submit"
          className="shrink-0 rounded-md bg-brand-600 px-4 py-2 text-sm font-medium text-white hover:bg-brand-700"
        >
          Add
        </button>
      </form>
      )}

      <ul className="mt-4 divide-y divide-slate-100 rounded-lg border border-slate-200 bg-white">
        {categories === null && !error && <li className="px-4 py-3 text-sm text-slate-500">Loading…</li>}
        {categories?.map((category) => (
          <li key={category.id} className="flex items-center gap-3 px-4 py-2.5 text-sm">
            {editing?.id === category.id ? (
              <form onSubmit={handleRename} className="flex flex-1 gap-2">
                <input
                  value={editing.name}
                  onChange={(event) => setEditing({ ...editing, name: event.target.value })}
                  maxLength={60}
                  aria-label={`New name for ${category.name}`}
                  className={inputClass}
                  autoFocus
                />
                <button type="submit" className={buttonClass}>Save</button>
                <button type="button" onClick={() => setEditing(null)} className={buttonClass}>Cancel</button>
              </form>
            ) : (
              <>
                <span className={`flex-1 ${category.active ? '' : 'text-slate-400'}`}>{category.name}</span>
                {!category.active && <StatusBadge active={false} />}
                {canEdit && (
                <>
                <button type="button" onClick={() => setEditing({ id: category.id, name: category.name })} className={buttonClass}>
                  Rename
                </button>
                <button type="button" onClick={() => toggle(category)} className={buttonClass}>
                  {category.active ? 'Deactivate' : 'Activate'}
                </button>
                <button
                  type="button"
                  onClick={() => remove(category)}
                  aria-label={`Delete ${category.name}`}
                  className="rounded-md border border-red-200 bg-white px-2.5 py-1 text-xs text-red-700 hover:bg-red-50"
                >
                  Delete
                </button>
                </>
                )}
              </>
            )}
          </li>
        ))}
      </ul>
    </div>
  )
}
