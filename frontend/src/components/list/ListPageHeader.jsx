import { Link, useLocation } from 'react-router'
import { usePermissions } from '../../auth/authContext'
import Alert from '../Alert'

/** Title, "New ..." button (not for viewers), and the one-off "Saved ..." message passed by a form. */
export default function ListPageHeader({ title, newPath, newLabel }) {
  const flashMessage = useLocation().state?.message
  const { canEdit } = usePermissions()

  return (
    <>
      <div className="flex items-center justify-between">
        <h1 className="text-2xl font-semibold">{title}</h1>
        {canEdit && (
          <Link
            to={newPath}
            className="rounded-md bg-brand-600 px-4 py-2 text-sm font-medium text-white hover:bg-brand-700"
          >
            {newLabel}
          </Link>
        )}
      </div>
      <Alert kind="success">{flashMessage}</Alert>
    </>
  )
}
