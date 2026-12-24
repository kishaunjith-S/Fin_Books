import { Suspense, useCallback, useState } from 'react'
import { Outlet, useLocation } from 'react-router'
import { PageSkeleton } from '../Skeleton'
import { useMediaQuery } from '../../hooks/useMediaQuery'
import { useTheme } from '../../theme/themeContext'
import MobileNav from './MobileNav'
import Sidebar from './Sidebar'
import TopBar from './TopBar'

// The frame around every page: sidebar on the left, top bar, then the page itself.
export default function AppLayout() {
  const { appearance, setAppearance } = useTheme()
  const { pathname } = useLocation()
  // On a phone-sized screen the menu is a drawer opened from the top bar, so pages get the full width.
  const narrow = useMediaQuery('(max-width: 767px)')
  const [menuOpen, setMenuOpen] = useState(false)
  const closeMenu = useCallback(() => setMenuOpen(false), [])

  return (
    // print: classes apply only on paper: the sidebar and top bar are left out, so only the page prints.
    <div className="flex min-h-screen bg-slate-50 text-slate-800 print:block print:bg-white">
      {narrow ? (
        <MobileNav open={menuOpen} onClose={closeMenu} />
      ) : (
        <div className="contents print:hidden">
          <Sidebar collapsed={appearance.collapsed}
            onToggle={() => setAppearance({ collapsed: !appearance.collapsed })} />
        </div>
      )}

      <div className="flex min-w-0 flex-1 flex-col">
        <TopBar onOpenMenu={narrow ? () => setMenuOpen(true) : undefined} />
        <main className="flex-1 px-4 py-6 sm:px-6 lg:px-8 print:p-0">
          {/* The page that matches the current URL renders here; a new page fades in. */}
          <div key={pathname} className="mx-auto max-w-[1400px] animate-fade-in print:max-w-none print:animate-none">
            {/* While a page's file downloads, the sidebar and top bar stay and a placeholder shows. */}
            <Suspense fallback={<PageSkeleton />}>
              <Outlet />
            </Suspense>
          </div>
        </main>
      </div>
    </div>
  )
}
