import { useEffect, useId, useRef, useState } from 'react'

/**
 * A button that opens a small menu below it. Closes on a click outside, on Escape (focus goes
 * back to the button) and after choosing an item. children is a function given close().
 */
export default function Menu({ label, button, align = 'right', children, buttonClassName = '' }) {
  const [open, setOpen] = useState(false)
  const root = useRef(null)
  const trigger = useRef(null)
  const id = useId()

  useEffect(() => {
    if (!open) return undefined
    const onPointer = (event) => { if (!root.current?.contains(event.target)) setOpen(false) }
    const onKey = (event) => {
      if (event.key === 'Escape') { setOpen(false); trigger.current?.focus() }
    }
    document.addEventListener('mousedown', onPointer)
    document.addEventListener('keydown', onKey)
    return () => { document.removeEventListener('mousedown', onPointer); document.removeEventListener('keydown', onKey) }
  }, [open])

  const close = () => setOpen(false)
  return (
    <div ref={root} className="relative">
      <button ref={trigger} type="button" aria-label={label} aria-haspopup="true" aria-expanded={open} aria-controls={id}
        onClick={() => setOpen((value) => !value)} className={buttonClassName}>
        {button}
      </button>
      {open && (
        <div id={id}
          className={`card absolute z-30 mt-2 min-w-56 origin-top-right animate-pop-in p-1.5 shadow-lg ${align === 'right' ? 'right-0' : 'left-0'}`}>
          {children(close)}
        </div>
      )}
    </div>
  )
}

export const menuItemClass =
  'flex w-full items-center gap-2.5 rounded-md px-2.5 py-2 text-left text-sm text-slate-700 transition-colors hover:bg-slate-100 hover:text-slate-900'
