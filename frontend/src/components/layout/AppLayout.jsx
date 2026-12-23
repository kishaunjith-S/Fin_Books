import { Outlet } from 'react-router'
import Sidebar from './Sidebar'

// The frame around every page: sidebar on the left, top bar, then the page itself.
export default function AppLayout() {
  return (
    // print: classes apply only on paper: the sidebar and top bar are left out, so only the page prints.
    <div className="flex min-h-screen bg-slate-50 text-slate-800 print:block print:bg-white">
      <div className="contents print:hidden">
        <Sidebar />
      </div>

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="flex h-14 items-center justify-between border-b border-slate-200 bg-white px-6 print:hidden">
          <span className="text-sm text-slate-500">Demo Company</span>
        </header>

        <main className="flex-1 p-6 print:p-0">
          {/* The page that matches the current URL renders here. */}
          <Outlet />
        </main>
      </div>
    </div>
  )
}
