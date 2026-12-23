import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router'
import { errorMessage } from '../api/errors'
import { GST_STATES } from '../constants/gstStates'
import { toFormValues } from '../utils/validation'

/**
 * The state and actions of a create/edit form page for one record (a customer, a vendor, ...).
 *
 * options:
 *   id          undefined for "new", otherwise the record id from the URL
 *   emptyValues the form's starting values (all strings)
 *   validate    values -> { field: message }
 *   api         { get, create, update, setActive, remove }
 *   listPath    where to go after saving or deleting, e.g. "/vendors"
 *   toRequest   form values -> request body (optional; default sends the values as they are)
 *   nameOf      record -> the name shown in the title and messages (optional; default displayName)
 */
export default function useRecordForm({
  id,
  emptyValues,
  validate,
  api,
  listPath,
  toRequest = (values) => values,
  nameOf = (record) => record.displayName,
}) {
  const isEdit = id !== undefined
  const navigate = useNavigate()

  const [values, setValues] = useState(emptyValues)
  const [fieldErrors, setFieldErrors] = useState({})
  const [formError, setFormError] = useState(null)
  const [saving, setSaving] = useState(false)
  // Edit mode only: the record as last returned by the server (status, timestamps).
  const [record, setRecord] = useState(null)
  const [loadError, setLoadError] = useState(null)

  useEffect(() => {
    if (!isEdit) return
    let ignore = false
    api
      .get(id)
      .then((loaded) => {
        if (ignore) return
        setRecord(loaded)
        setValues(toFormValues(loaded, emptyValues))
      })
      .catch((err) => {
        if (!ignore) setLoadError(errorMessage(err))
      })
    return () => {
      ignore = true
    }
    // emptyValues and api are module-level constants, so they never change.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id, isEdit])

  function handleChange(name, value) {
    const changes = { [name]: value }

    // Convenience: a GSTIN starts with the state code, so fill the state if it is still empty.
    if (name === 'gstin' && 'stateCode' in values && !values.stateCode) {
      const prefix = value.slice(0, 2)
      if (GST_STATES.some((state) => state.code === prefix)) changes.stateCode = prefix
    }

    setValues((previous) => ({ ...previous, ...changes }))
    // Clear the error of every field that just changed (including an auto-filled state).
    setFieldErrors((previous) => {
      const next = { ...previous }
      for (const key of Object.keys(changes)) delete next[key]
      return next
    })
  }

  // Props for one input: its value, and an onChange that also clears its error.
  function bind(name) {
    return {
      id: name,
      name,
      value: values[name],
      'aria-invalid': fieldErrors[name] ? true : undefined,
      'aria-describedby': fieldErrors[name] ? `${name}-error` : undefined,
      onChange: (event) => handleChange(name, event.target.value),
    }
  }

  async function handleSubmit(event) {
    event.preventDefault() // stop the browser's own full-page form submit
    setFormError(null)

    const errors = validate(values)
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors)
      return
    }

    setSaving(true)
    try {
      const body = toRequest(values)
      const saved = isEdit ? await api.update(id, body) : await api.create(body)
      navigate(listPath, { state: { message: `Saved "${nameOf(saved)}".` } })
    } catch (err) {
      // 400: the backend's field errors go next to the matching inputs.
      // 409 and others: one message above the form.
      const serverFieldErrors = err?.response?.data?.fieldErrors
      if (serverFieldErrors) setFieldErrors(serverFieldErrors)
      setFormError(errorMessage(err))
      setSaving(false)
    }
  }

  async function toggleActive() {
    setFormError(null)
    try {
      setRecord(await api.setActive(id, !record.active))
    } catch (err) {
      setFormError(errorMessage(err))
    }
  }

  async function remove() {
    if (!window.confirm(`Delete "${nameOf(record)}" permanently? This cannot be undone.`)) return
    setFormError(null)
    try {
      await api.remove(id)
      navigate(listPath, { state: { message: `Deleted "${nameOf(record)}".` } })
    } catch (err) {
      setFormError(errorMessage(err))
    }
  }

  return {
    isEdit,
    values,
    fieldErrors,
    formError,
    saving,
    record,
    recordName: record ? nameOf(record) : '',
    loadError,
    loading: isEdit && !record && !loadError,
    bind,
    handleChange,
    handleSubmit,
    toggleActive,
    remove,
  }
}
