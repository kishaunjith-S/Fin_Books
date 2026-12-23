import { Link } from 'react-router'
import { usePermissions } from '../../auth/authContext'
import Alert from '../Alert'
import StatusBadge from '../StatusBadge'

/**
 * The frame shared by create/edit pages: back link, title with status, error banner,
 * the form's sections (children), and the Save / Cancel / Mark inactive / Delete bar.
 * `form` is the object returned by useRecordForm. hasStatus={false} for records with no
 * active/inactive status (expenses): no badge and no "Mark as inactive" button.
 */
export default function RecordFormLayout({
  form, listPath, listLabel, newTitle, createLabel, hasStatus = true, children,
}) {
  const { isEdit, record, loadError, loading, formError, saving, handleSubmit, toggleActive, remove } = form
  const { canEdit } = usePermissions()

  if (loadError) {
    return (
      <div>
        <Alert>{loadError}</Alert>
        <Link to={listPath} className="mt-4 inline-block text-sm text-brand-600 hover:underline">
          Back to {listLabel.toLowerCase()}
        </Link>
      </div>
    )
  }
  if (loading) return <p className="text-sm text-slate-500">Loading…</p>

  return (
    <div className="max-w-3xl">
      <Link to={listPath} className="text-sm text-brand-600 hover:underline">
        ← {listLabel}
      </Link>
      <div className="mt-2 flex items-center gap-3">
        <h1 className="text-2xl font-semibold">{isEdit ? form.recordName : newTitle}</h1>
        {isEdit && hasStatus && <StatusBadge active={record.active} />}
      </div>

      <Alert>{formError}</Alert>
      {!canEdit && <p className="mt-2 text-sm text-slate-500">You have view-only access.</p>}

      {/* noValidate: we show our own messages instead of the browser's pop-ups. */}
      <form onSubmit={handleSubmit} noValidate className="mt-5 space-y-6">
        {/* A disabled fieldset disables every input inside it: viewers can read, not type. */}
        <fieldset disabled={!canEdit} className="space-y-6">
          {children}
        </fieldset>

        {canEdit && (
        <div className="flex items-center gap-3">
          <button
            type="submit"
            disabled={saving}
            className="rounded-md bg-brand-600 px-4 py-2 text-sm font-medium text-white hover:bg-brand-700 disabled:opacity-50"
          >
            {saving ? 'Saving…' : isEdit ? 'Save changes' : createLabel}
          </button>
          <Link to={listPath} className="rounded-md px-4 py-2 text-sm text-slate-600 hover:bg-slate-100">
            Cancel
          </Link>

          {isEdit && (
            <div className="ml-auto flex gap-2">
              {hasStatus && (
                <button
                  type="button"
                  onClick={toggleActive}
                  className="rounded-md border border-slate-300 bg-white px-3 py-2 text-sm hover:bg-slate-50"
                >
                  {record.active ? 'Mark as inactive' : 'Mark as active'}
                </button>
              )}
              <button
                type="button"
                onClick={remove}
                className="rounded-md border border-red-200 bg-white px-3 py-2 text-sm text-red-700 hover:bg-red-50"
              >
                Delete
              </button>
            </div>
          )}
        </div>
        )}
      </form>
    </div>
  )
}

/** A white card with a heading, used for each group of fields. */
export function FormSection({ title, children }) {
  return (
    <section className="rounded-lg border border-slate-200 bg-white p-5">
      <h2 className="mb-4 font-medium">{title}</h2>
      {children}
    </section>
  )
}
