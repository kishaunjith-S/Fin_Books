# 016: Themes and a small design system in CSS

Date: 2026-12-24 · Status: Accepted

## Context
The screens worked, but they looked like a plain prototype. Each page repeated long strings of Tailwind classes for buttons, inputs and cards, so there was no single place to change the look. People also wanted to choose the look themselves: dark mode, their own accent colour, and a denser layout for long lists. The constraints:
- **The CSP** (ADR 014) allows `script-src 'self'` only, so no inline `<script>` in `index.html`.
- **No server change:** the look is a personal choice per browser, not organization data.
- **Charts must stay readable** in both modes, and colour must not be the only way to tell the series apart.
- **The existing 133 frontend tests** find things by role and name, so the redesign must keep the accessible names.

## Decision
- **Everything is a CSS variable, set by attributes on `<html>`:** `data-theme` (light or dark), `data-accent` (blue, indigo, violet, teal, emerald, rose), `data-density` (comfortable or compact) and `data-sidebar` (dark or light). `index.css` maps Tailwind's `brand-*` colours to `--accent-*` variables, so `bg-brand-600` follows the accent everywhere without changing any component.
- **Dark mode re-points the slate scale.** Inside `[data-theme=dark]`, `--color-slate-50 … 900` and the red, emerald, amber and sky tints are redefined, so the existing `text-slate-800` and `bg-slate-50` classes turn dark without adding `dark:` to each element. `bg-white` became `bg-surface`. White itself is not redefined, because `text-white` on buttons must stay white. Printing always uses the light colours (`@media screen` only).
- **Compact density changes Tailwind's `--spacing` unit,** so every padding and gap shrinks together.
- **Shared component classes** in `@layer components`: `.btn` (`-primary`, `-secondary`, `-success`, `-danger`, `-ghost`, `-sm`), `.input`, `.card`, `.card-hover`, `.link`, `.skeleton`. A one-off script replaced the repeated class strings in 34 files.
- **The choice is stored in `localStorage` (`finbooks.appearance`)** and applied by `ThemeProvider`. "Match my device" follows `prefers-color-scheme` live. To avoid a flash of the wrong theme, `public/theme-init.js` sets the attributes before the page draws. It is a separate file, not an inline script, so the CSP stays strict. Unknown saved values fall back to the defaults.
- **Chart colours are variables too** (`--chart-sales`, `--chart-expenses`), with separate light and dark steps of the same two hues. Both pairs pass the palette check (lightness band, chroma, colour-blind separation, contrast) against their own surface. The chart keeps its legend and its "Show as a table" view.
- **The layout:**
  - a collapsible icon sidebar in groups (Sales, Purchases, Accountant, Organization); under 768 px it becomes a slide-in drawer opened from a menu button in the top bar
  - a top bar with a "New" quick-create menu, a light/dark switch and an account menu
  - an Appearance page under Organization
  - skeleton placeholders instead of "Loading…" text (screen readers still hear "Loading…")
  - split-screen login, sign-up and invitation pages
  - icons from lucide-react (tree-shaken, only the icons used are bundled)
  - the Inter variable font bundled with the app (`@fontsource-variable/inter`), so no request goes to a font CDN
- **Motion is small and optional:** a 180 ms fade on page change and a pop-in on menus, both turned off under `prefers-reduced-motion`.

## Consequences
- A new colour or theme is a few CSS variables. Components never name a hex colour (only the small drawings on the Appearance page do, because they must show the other theme).
- Re-pointing the slate scale means `slate-900` is a light colour in dark mode. Code that needs a fixed colour must use a hex value or a variable, not a slate step.
- The look is per browser: it does not follow a person to another device. Saving it on the user account is possible later if people ask.
- About 10 KB of extra CSS (gzipped), plus the font files the browser needs (Latin about 48 KB, fetched once and cached).
