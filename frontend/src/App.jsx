import { lazy, Suspense } from 'react'
import { Route, Routes } from 'react-router'
import { PageSkeleton } from './components/Skeleton'
import RequireAuth from './auth/RequireAuth'
import AppLayout from './components/layout/AppLayout'
const InvitePage = lazy(() => import('./pages/auth/InvitePage'))
const LoginPage = lazy(() => import('./pages/auth/LoginPage'))
const SignupPage = lazy(() => import('./pages/auth/SignupPage'))
const DashboardPage = lazy(() => import('./pages/DashboardPage'))
const InvoiceListPage = lazy(() => import('./pages/invoices/InvoiceListPage'))
const InvoicePage = lazy(() => import('./pages/invoices/InvoicePage'))
const ItemFormPage = lazy(() => import('./pages/items/ItemFormPage'))
const ItemListPage = lazy(() => import('./pages/items/ItemListPage'))
const ExpenseCategoriesPage = lazy(() => import('./pages/expenses/ExpenseCategoriesPage'))
const ExpenseFormPage = lazy(() => import('./pages/expenses/ExpenseFormPage'))
const ExpenseListPage = lazy(() => import('./pages/expenses/ExpenseListPage'))
const NotFoundPage = lazy(() => import('./pages/NotFoundPage'))
const TeamPage = lazy(() => import('./pages/team/TeamPage'))
const ActivityPage = lazy(() => import('./pages/activity/ActivityPage'))
const AppearancePage = lazy(() => import('./pages/settings/AppearancePage'))
const ReportsPage = lazy(() => import('./pages/reports/ReportsPage'))
const AccountsPage = lazy(() => import('./pages/accounts/AccountsPage'))
const AccountLedgerPage = lazy(() => import('./pages/accounts/AccountLedgerPage'))
const JournalFormPage = lazy(() => import('./pages/journals/JournalFormPage'))
const JournalListPage = lazy(() => import('./pages/journals/JournalListPage'))
const JournalPage = lazy(() => import('./pages/journals/JournalPage'))
const PaymentFormPage = lazy(() => import('./pages/payments/PaymentFormPage'))
const PaymentListPage = lazy(() => import('./pages/payments/PaymentListPage'))
const PaymentPage = lazy(() => import('./pages/payments/PaymentPage'))
const CustomerFormPage = lazy(() => import('./pages/customers/CustomerFormPage'))
const CustomerListPage = lazy(() => import('./pages/customers/CustomerListPage'))
const VendorFormPage = lazy(() => import('./pages/vendors/VendorFormPage'))
const VendorListPage = lazy(() => import('./pages/vendors/VendorListPage'))

// Every page is its own file in the build, downloaded the first time it is opened, so the
// login page does not wait for the invoice editor or the reports. The layout and the route
// guard stay in the main file because every signed-in page needs them.

// The route table: which page renders for which URL.
// /login, /signup and /invite/:token are open to anyone. Everything else sits inside <RequireAuth>,
// which sends signed-out visitors to /login; routes nested inside <AppLayout> render
// in its <Outlet />, so every page shares the same sidebar and top bar.
function App() {
  return (
    <Suspense fallback={<PageSkeleton />}>
    <Routes>
      <Route path="login" element={<LoginPage />} />
      <Route path="signup" element={<SignupPage />} />
      <Route path="invite/:token" element={<InvitePage />} />
      <Route element={<RequireAuth />}>
        <Route element={<AppLayout />}>
          <Route index element={<DashboardPage />} />
          <Route path="customers" element={<CustomerListPage />} />
          <Route path="customers/new" element={<CustomerFormPage />} />
          <Route path="customers/:id" element={<CustomerFormPage />} />
          <Route path="vendors" element={<VendorListPage />} />
          <Route path="vendors/new" element={<VendorFormPage />} />
          <Route path="vendors/:id" element={<VendorFormPage />} />
          <Route path="items" element={<ItemListPage />} />
          <Route path="items/new" element={<ItemFormPage />} />
          <Route path="items/:id" element={<ItemFormPage />} />
          <Route path="invoices" element={<InvoiceListPage />} />
          <Route path="invoices/new" element={<InvoicePage />} />
          <Route path="invoices/:id" element={<InvoicePage />} />
          <Route path="payments" element={<PaymentListPage />} />
          <Route path="payments/new" element={<PaymentFormPage />} />
          <Route path="payments/:id" element={<PaymentPage />} />
          <Route path="expenses" element={<ExpenseListPage />} />
          <Route path="expenses/new" element={<ExpenseFormPage />} />
          <Route path="expenses/categories" element={<ExpenseCategoriesPage />} />
          <Route path="expenses/:id" element={<ExpenseFormPage />} />
          <Route path="accounts" element={<AccountsPage />} />
          <Route path="accounts/:id" element={<AccountLedgerPage />} />
          <Route path="journals" element={<JournalListPage />} />
          <Route path="journals/new" element={<JournalFormPage />} />
          <Route path="journals/:id" element={<JournalPage />} />
          <Route path="reports" element={<ReportsPage />} />
          <Route path="team" element={<TeamPage />} />
          <Route path="activity" element={<ActivityPage />} />
          <Route path="settings/appearance" element={<AppearancePage />} />
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Route>
    </Routes>
    </Suspense>
  )
}

export default App
