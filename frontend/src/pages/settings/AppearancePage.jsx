import { Check, Monitor, Moon, RotateCcw, Sun } from 'lucide-react'
import { useTheme } from '../../theme/themeContext'
import { ACCENTS, DEFAULTS, DENSITIES, MODES, SIDEBARS } from '../../theme/themeOptions'

const MODE_ICONS = { light: Sun, dark: Moon, system: Monitor }

/** A small drawing of the app in light or dark, for the mode choices. */
function MiniPreview({ dark, half }) {
  const shell = dark ? 'bg-[#0a1120]' : 'bg-[#f8fafc]'
  const card = dark ? 'bg-[#111a2e] border-[#243049]' : 'bg-[#ffffff] border-[#e2e8f0]'
  const line = dark ? 'bg-[#34425d]' : 'bg-[#e2e8f0]'
  return (
    <div aria-hidden="true" className={`flex h-20 overflow-hidden rounded-md border ${dark ? 'border-[#243049]' : 'border-[#e2e8f0]'} ${half ? 'w-1/2' : 'w-full'}`}>
      <div className="w-1/4 bg-[#0f172a] p-1.5"><div className="h-1.5 w-3/4 rounded bg-brand-500" /></div>
      <div className={`flex-1 space-y-1.5 p-2 ${shell}`}>
        <div className={`h-2 w-1/2 rounded ${line}`} />
        <div className={`rounded border p-1.5 ${card}`}><div className={`h-1.5 w-2/3 rounded ${line}`} /><div className="mt-1 h-1.5 w-1/3 rounded bg-brand-500" /></div>
      </div>
    </div>
  )
}

function Section({ title, description, children }) {
  return (
    <fieldset className="card p-6">
      <legend className="sr-only">{title}</legend>
      <div aria-hidden="true" className="text-base font-semibold text-slate-900">{title}</div>
      <p className="mt-1 text-sm text-slate-500">{description}</p>
      <div className="mt-5">{children}</div>
    </fieldset>
  )
}

/** A radio button drawn as a selectable tile; the real radio stays for keyboards and screen readers. */
function Tile({ name, value, checked, onChange, children, className = '' }) {
  return (
    <label className={`relative cursor-pointer rounded-xl border-2 p-3 transition duration-150
      has-[:focus-visible]:ring-4 has-[:focus-visible]:ring-brand-500/25
      ${checked ? 'border-brand-500 bg-brand-50/60' : 'border-slate-200 hover:border-slate-300'} ${className}`}>
      <input type="radio" name={name} value={value} checked={checked} onChange={() => onChange(value)} className="sr-only" />
      {checked && (
        <span aria-hidden="true" className="absolute right-2 top-2 grid size-5 place-items-center rounded-full bg-brand-600 text-white">
          <Check className="size-3" strokeWidth={3} />
        </span>
      )}
      {children}
    </label>
  )
}

export default function AppearancePage() {
  const { appearance, setAppearance } = useTheme()
  const isDefault = ['mode', 'accent', 'density', 'sidebar'].every((key) => appearance[key] === DEFAULTS[key])

  return (
    <div className="max-w-4xl">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight text-slate-900">Appearance</h1>
          <p className="mt-1 text-sm text-slate-500">Make Fin_Books look the way you like. Saved in this browser; changes apply at once.</p>
        </div>
        <button type="button" className="btn btn-secondary btn-sm" disabled={isDefault}
          onClick={() => setAppearance({ mode: DEFAULTS.mode, accent: DEFAULTS.accent, density: DEFAULTS.density, sidebar: DEFAULTS.sidebar })}>
          <RotateCcw aria-hidden="true" className="size-4" /> Reset to defaults
        </button>
      </div>

      <div className="mt-6 space-y-5">
        <Section title="Theme" description="Light, dark, or follow your device's setting.">
          <div className="grid gap-3 sm:grid-cols-3">
            {MODES.map(({ value, label }) => {
              const Icon = MODE_ICONS[value]
              return (
                <Tile key={value} name="mode" value={value} checked={appearance.mode === value} onChange={(mode) => setAppearance({ mode })}>
                  {value === 'system'
                    ? <div className="flex"><MiniPreview half /><MiniPreview dark half /></div>
                    : <MiniPreview dark={value === 'dark'} />}
                  <span className="mt-2.5 flex items-center gap-2 text-sm font-medium text-slate-800">
                    <Icon aria-hidden="true" className="size-4 text-slate-500" /> {label}
                  </span>
                </Tile>
              )
            })}
          </div>
        </Section>

        <Section title="Accent colour" description="Used for buttons, links, the active menu entry and highlights.">
          <div className="flex flex-wrap gap-3">
            {ACCENTS.map(({ value, label, swatch }) => (
              <label key={value} title={label}
                className="group flex cursor-pointer flex-col items-center gap-1.5 text-xs font-medium text-slate-600">
                <input type="radio" name="accent" value={value} checked={appearance.accent === value}
                  onChange={() => setAppearance({ accent: value })} className="peer sr-only" />
                <span aria-hidden="true" style={{ backgroundColor: swatch }}
                  className="grid size-10 place-items-center rounded-full ring-offset-2 ring-offset-[var(--surface)] transition
                    group-hover:scale-105 peer-checked:ring-2 peer-checked:ring-slate-800 peer-focus-visible:ring-4 peer-focus-visible:ring-brand-500/40">
                  {appearance.accent === value && <Check className="size-4 text-white" strokeWidth={3} />}
                </span>
                {label}
              </label>
            ))}
          </div>
        </Section>

        <div className="grid gap-5 md:grid-cols-2">
          <Section title="Density" description="Compact fits more rows on the screen.">
            <div className="grid grid-cols-2 gap-3">
              {DENSITIES.map(({ value, label }) => (
                <Tile key={value} name="density" value={value} checked={appearance.density === value} onChange={(density) => setAppearance({ density })}>
                  <div aria-hidden="true" className={value === 'compact' ? 'space-y-1 py-1' : 'space-y-2 py-1'}>
                    {[0, 1, 2].map((i) => <div key={i} className="h-1.5 rounded bg-slate-200" />)}
                  </div>
                  <span className="mt-2 block text-sm font-medium text-slate-800">{label}</span>
                </Tile>
              ))}
            </div>
          </Section>

          <Section title="Sidebar" description="A dark sidebar, or one that matches the page.">
            <div className="grid grid-cols-2 gap-3">
              {SIDEBARS.map(({ value, label }) => (
                <Tile key={value} name="sidebar" value={value} checked={appearance.sidebar === value} onChange={(sidebar) => setAppearance({ sidebar })}>
                  <div aria-hidden="true" className="flex h-10 overflow-hidden rounded-md border border-slate-200">
                    <div className={`w-1/3 ${value === 'dark' ? 'bg-[#0f172a]' : 'bg-surface border-r border-slate-200'}`} />
                    <div className="flex-1 bg-slate-50" />
                  </div>
                  <span className="mt-2 block text-sm font-medium text-slate-800">{label}</span>
                </Tile>
              ))}
            </div>
          </Section>
        </div>
      </div>
    </div>
  )
}
