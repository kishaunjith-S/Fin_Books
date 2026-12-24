import { useEffect, useState } from 'react'
import { Link, useLocation, useParams } from 'react-router'
import { errorMessage } from '../../api/errors'
import { getInvoice } from '../../api/invoices'
import Alert from '../../components/Alert'
import InvoiceEditor from './InvoiceEditor'
import { fromInvoice, newInvoice } from './invoiceForm'
import InvoiceView from './InvoiceView'
import { RecordSkeleton } from '../../components/Skeleton'

/**
 * /invoices/new -> the editor, empty.
 * /invoices/:id -> loads the invoice: a draft opens in the editor, anything else in the
 * read-only view (an issued invoice is a legal document and never changes).
 *
 * The key includes location.key, a new value on every navigation, so going to the same URL
 * again (after issuing, the editor navigates to its own /invoices/:id) mounts a fresh page
 * that loads the invoice again instead of keeping the editor's old state.
 */
export default function InvoicePage() {
  const { id } = useParams()
  const location = useLocation()
  return id === undefined
    ? <InvoiceEditor key={location.key} initialValues={newInvoice()} />
    : <SavedInvoice key={location.key} id={id} />
}

function SavedInvoice({ id }) {
  const [invoice, setInvoice] = useState(null)
  const [loadError, setLoadError] = useState(null)

  useEffect(() => {
    let ignore = false
    getInvoice(id)
      .then((loaded) => {
        if (!ignore) setInvoice(loaded)
      })
      .catch((err) => {
        if (!ignore) setLoadError(errorMessage(err))
      })
    return () => {
      ignore = true
    }
  }, [id])

  if (loadError) {
    return (
      <div>
        <Alert>{loadError}</Alert>
        <Link to="/invoices" className="link mt-4 inline-block text-sm">
          Back to invoices
        </Link>
      </div>
    )
  }
  if (!invoice) return <RecordSkeleton />

  return invoice.status === 'DRAFT'
    ? <InvoiceEditor draft={invoice} initialValues={fromInvoice(invoice)} />
    : <InvoiceView invoice={invoice} onChange={setInvoice} />
}
