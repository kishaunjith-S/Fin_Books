import { X } from 'lucide-react'
import { useEffect, useRef } from 'react'
import Sidebar from './Sidebar'

/**
 * The menu as a drawer that slides in from the left, for phone-sized screens. It is a modal
 * dialog: focus moves into it, Escape or a tap outside closes it, and the page behind does
 * not scroll while it is open.
 */
export default function MobileNav({ open, onClose }) {
  const panel = useRef(null)

  useEffect(() => {
    if (!open) return undefined
    const onKey = (event) => event.key === 'Escape' && onClose()
    document.addEventListener('keydown', onKey)
    const { overflow } = document.body.style
    document.body.style.overflow = 'hidden'
    panel.current?.querySelector('a, button')?.focus()
    return () => {
      document.removeEventListener('keydown', onKey)
      document.body.style.overflow = overflow
    }
  }, [open, onClose])

  if (!open) return null
  return (
    <div className="fixed inset-0 z-40 md:hidden print:hidden">
      <div aria-hidden="true" className="absolute inset-0 animate-fade-in bg-slate-950/60" onClick={onClose} />
      <div ref={panel} role="dialog" aria-modal="true" aria-label="Menu" className="relative h-full w-72 max-w-[85vw] animate-slide-in shadow-2xl">
        <Sidebar drawer onNavigate={onClose} />
        <button type="button" onClick={onClose} aria-label="Close menu"
          className="absolute right-3 top-3.5 grid size-8 place-items-center rounded-lg text-[var(--sidebar-muted)] hover:bg-[var(--sidebar-hover)] hover:text-[var(--sidebar-active-text)]">
          <X aria-hidden="true" className="size-5" />
        </button>
      </div>
    </div>
  )
}
