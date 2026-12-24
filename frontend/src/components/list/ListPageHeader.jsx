import { Plus } from 'lucide-react'
import { Link, useLocation } from 'react-router'
import { usePermissions } from '../../auth/authContext'
import Alert from '../Alert'

/** Title, "New ..." button (not for viewers), and the one-off "Saved ..." message passed by a form. */
export default function ListPageHeader({ title, newPath, newLabel }) {
  const flashMessage = useLocation().state?.message
  const { canEdit } = usePermissions()

  return (
    <>
      <div className="flex items-center justify-between gap-3">
        <h1 className="text-2xl font-semibold tracking-tight text-slate-900">{title}</h1>
        {canEdit && (
          <Link
            to={newPath}
            className="btn btn-primary"
          >
            <Plus aria-hidden="true" className="size-4" /> {newLabel}
          </Link>
        )}
      </div>
      <Alert kind="success">{flashMessage}</Alert>
    </>
  )
}
