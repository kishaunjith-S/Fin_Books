import { Route, Routes } from 'react-router'
import RequireAuth from './auth/RequireAuth'
import AppLayout from './components/layout/AppLayout'
import InvitePage from './pages/auth/InvitePage'
import LoginPage from './pages/auth/LoginPage'
import SignupPage from './pages/auth/SignupPage'
import DashboardPage from './pages/DashboardPage'
import InvoiceListPage from './pages/invoices/InvoiceListPage'
import InvoicePage from './pages/invoices/InvoicePage'
import ItemFormPage from './pages/items/ItemFormPage'
import ItemListPage from './pages/items/ItemListPage'
import ExpenseCategoriesPage from './pages/expenses/ExpenseCategoriesPage'
import ExpenseFormPage from './pages/expenses/ExpenseFormPage'
import ExpenseListPage from './pages/expenses/ExpenseListPage'
import NotFoundPage from './pages/NotFoundPage'
import TeamPage from './pages/team/TeamPage'
import ActivityPage from './pages/activity/ActivityPage'
import AppearancePage from './pages/settings/AppearancePage'
import ReportsPage from './pages/reports/ReportsPage'
import AccountsPage from './pages/accounts/AccountsPage'
import AccountLedgerPage from './pages/accounts/AccountLedgerPage'
import JournalFormPage from './pages/journals/JournalFormPage'
import JournalListPage from './pages/journals/JournalListPage'
import JournalPage from './pages/journals/JournalPage'
import PaymentFormPage from './pages/payments/PaymentFormPage'
import PaymentListPage from './pages/payments/PaymentListPage'
import PaymentPage from './pages/payments/PaymentPage'
import CustomerFormPage from './pages/customers/CustomerFormPage'
import CustomerListPage from './pages/customers/CustomerListPage'
import VendorFormPage from './pages/vendors/VendorFormPage'
import VendorListPage from './pages/vendors/VendorListPage'

// The route table: which page renders for which URL.
// /login, /signup and /invite/:token are open to anyone. Everything else sits inside <RequireAuth>,
// which sends signed-out visitors to /login; routes nested inside <AppLayout> render
// in its <Outlet />, so every page shares the same sidebar and top bar.
function App() {
  return (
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
  )
}

export default App
