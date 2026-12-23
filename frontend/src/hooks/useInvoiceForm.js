import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router'
import { listCustomers } from '../api/customers'
import { errorMessage } from '../api/errors'
import { createInvoice, deleteInvoice, issueInvoice, previewInvoice, updateInvoice } from '../api/invoices'
import { listItems } from '../api/items'
import {
  applyCustomer,
  applyInvoiceDate,
  applyItem,
  newLine,
  toInvoiceRequest,
  validateInvoice,
} from '../pages/invoices/invoiceForm'
import useDebouncedValue from './useDebouncedValue'

// The pickers list up to this many active customers / items (a searchable picker can come later).
const PICKER_SIZE = 100
const PREVIEW_DELAY_MS = 400

/**
 * State and actions of the draft invoice editor.
 * Unlike useRecordForm it has lines, a live preview of the totals, and an Issue action.
 *
 *   draft         undefined for a new invoice, otherwise the saved draft (InvoiceResponse)
 *   initialValues the form values to start from
 */
export default function useInvoiceForm({ draft, initialValues }) {
  const navigate = useNavigate()
  const isEdit = draft !== undefined

  const [values, setValues] = useState(initialValues)
  const [errors, setErrors] = useState({})
  const [formError, setFormError] = useState(null)
  const [busy, setBusy] = useState(false)
  const [customers, setCustomers] = useState([])
  const [items, setItems] = useState([])

  // Load the pickers once.
  useEffect(() => {
    let ignore = false
    const page = { active: true, page: 0, size: PICKER_SIZE }
    Promise.all([listCustomers(page), listItems(page)])
      .then(([customerPage, itemPage]) => {
        if (ignore) return
        setCustomers(customerPage.content)
        setItems(itemPage.content)
      })
      .catch((err) => {
        if (!ignore) setFormError(errorMessage(err))
      })
    return () => {
      ignore = true
    }
  }, [])

  const customerById = (id) => customers.find((customer) => String(customer.id) === String(id))

  // --- the live preview ---
  // The request as text identifies one preview. It is null while the form has errors,
  // since the backend would only answer 400; the last good totals then stay on screen, dimmed.
  const requestJson = Object.keys(validateInvoice(values)).length === 0
    ? JSON.stringify(toInvoiceRequest(values))
    : null
  const debouncedJson = useDebouncedValue(requestJson, PREVIEW_DELAY_MS)
  const [preview, setPreview] = useState({ key: null, data: draft ?? null, error: null })

  useEffect(() => {
    if (debouncedJson === null) return
    // Cancels the request if the user types again before it answers, so an older,
    // slower answer can never overwrite a newer one.
    const controller = new AbortController()
    previewInvoice(JSON.parse(debouncedJson), controller.signal)
      .then((data) => setPreview({ key: debouncedJson, data, error: null }))
      .catch((err) => {
        if (controller.signal.aborted) return
        setPreview((previous) => ({ ...previous, key: debouncedJson, error: errorMessage(err) }))
      })
    return () => controller.abort()
  }, [debouncedJson])

  // --- editing ---

  function clearErrors(...names) {
    setErrors((previous) => {
      const next = { ...previous }
      for (const name of names) delete next[name]
      return next
    })
  }

  function setField(name, value) {
    if (name === 'customerId') {
      setValues((previous) => applyCustomer(previous, customerById(value)))
      clearErrors('customerId', 'dueDate')
    } else if (name === 'invoiceDate') {
      setValues((previous) => applyInvoiceDate(previous, value, customerById(previous.customerId)))
      clearErrors('invoiceDate', 'dueDate')
    } else {
      setValues((previous) => ({ ...previous, [name]: value }))
      clearErrors(name)
    }
  }

  function setLineField(index, name, value) {
    setValues((previous) => {
      const lines = [...previous.lines]
      lines[index] = name === 'itemId'
        ? applyItem(lines[index], items.find((item) => String(item.id) === value))
        : { ...lines[index], [name]: value }
      return { ...previous, lines }
    })
    // Choosing an item fills several fields at once; clear the errors of all of them.
    const fields = name === 'itemId' ? ['itemId', 'name', 'unitPrice', 'gstRate', 'hsnSacCode'] : [name]
    clearErrors(...fields.map((field) => `lines[${index}].${field}`))
  }

  function addLine() {
    setValues((previous) => ({ ...previous, lines: [...previous.lines, newLine()] }))
    clearErrors('lines')
  }

  function removeLine(index) {
    setValues((previous) => ({ ...previous, lines: previous.lines.filter((_, i) => i !== index) }))
    // Error keys hold positions ("lines[2].quantity"), which shift after a removal: drop them all.
    setErrors((previous) =>
      Object.fromEntries(Object.entries(previous).filter(([key]) => !key.startsWith('lines'))),
    )
  }

  // --- saving ---

  /** Checks and saves the draft. Returns the saved invoice, or null if it did not save. */
  async function save() {
    setFormError(null)
    const found = validateInvoice(values)
    setErrors(found)
    if (Object.keys(found).length > 0) {
      setFormError('Please fix the highlighted fields.')
      return null
    }
    const body = toInvoiceRequest(values)
    return isEdit ? updateInvoice(draft.id, body) : createInvoice(body)
  }

  /** Runs an action, turning a failure into messages (field errors next to their inputs). */
  async function run(action) {
    setBusy(true)
    try {
      await action()
    } catch (err) {
      const serverFieldErrors = err?.response?.data?.fieldErrors
      if (serverFieldErrors) setErrors(serverFieldErrors)
      setFormError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  function handleSave(event) {
    event.preventDefault()
    return run(async () => {
      const saved = await save()
      if (saved) navigate('/invoices', { state: { message: `Saved the draft for ${saved.customerName}.` } })
    })
  }

  function handleIssue() {
    if (!window.confirm('Issue this invoice with the next invoice number? It cannot be edited afterwards.')) return
    return run(async () => {
      // Save first, so the invoice issued is exactly what is on screen.
      const saved = await save()
      if (!saved) return
      const issued = await issueInvoice(saved.id)
      navigate(`/invoices/${issued.id}`, { state: { message: `Issued invoice ${issued.invoiceNumber}.` } })
    })
  }

  function handleDelete() {
    if (!window.confirm('Delete this draft permanently? This cannot be undone.')) return
    return run(async () => {
      await deleteInvoice(draft.id)
      navigate('/invoices', { state: { message: `Deleted the draft for ${draft.customerName}.` } })
    })
  }

  // A draft's customer or item that has since been made inactive is not in the pickers,
  // but must still show as chosen.
  const customerOptions = draft && !customerById(draft.customerId)
    ? [...customers, { id: draft.customerId, displayName: `${draft.customerName} (inactive)` }]
    : customers

  return {
    isEdit,
    values,
    errors,
    formError,
    busy,
    customerOptions,
    items,
    preview: preview.data,
    previewError: requestJson !== null && preview.key === requestJson ? preview.error : null,
    // True while the totals on screen are not for what is typed now.
    previewStale: requestJson === null || preview.key !== requestJson,
    setField,
    setLineField,
    addLine,
    removeLine,
    handleSave,
    handleIssue,
    handleDelete,
  }
}
