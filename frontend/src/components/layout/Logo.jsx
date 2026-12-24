/** The Fin_Books mark (an accent tile with a rising ledger line) and name. */
export default function Logo({ compact = false, className = '' }) {
  return (
    <span className={`inline-flex items-center gap-2.5 ${className}`}>
      <span aria-hidden="true"
        className="grid size-8 place-items-center rounded-lg bg-gradient-to-br from-brand-500 to-brand-700 shadow-sm ring-1 ring-white/10">
        <svg viewBox="0 0 24 24" className="size-5 text-white" fill="none" stroke="currentColor" strokeWidth="2.2"
          strokeLinecap="round" strokeLinejoin="round">
          <path d="M4 18h16" opacity=".55" />
          <path d="M5 14.5 9.5 10l3 3L19 6.5" />
          <path d="M15 6.5h4v4" />
        </svg>
      </span>
      <span className={compact ? 'sr-only' : 'text-[17px] font-semibold tracking-tight text-[var(--sidebar-brand)]'}>
        Fin<span className="text-brand-400">_</span>Books
      </span>
    </span>
  )
}
