import { Route, Routes } from 'react-router'
import AppLayout from './components/layout/AppLayout'
import DashboardPage from './pages/DashboardPage'
import InvoiceListPage from './pages/invoices/InvoiceListPage'
import InvoicePage from './pages/invoices/InvoicePage'
import ItemFormPage from './pages/items/ItemFormPage'
import ItemListPage from './pages/items/ItemListPage'
import NotFoundPage from './pages/NotFoundPage'
import PaymentFormPage from './pages/payments/PaymentFormPage'
import PaymentListPage from './pages/payments/PaymentListPage'
import PaymentPage from './pages/payments/PaymentPage'
import ComingSoonPage from './pages/ComingSoonPage'
import CustomerFormPage from './pages/customers/CustomerFormPage'
import CustomerListPage from './pages/customers/CustomerListPage'
import VendorFormPage from './pages/vendors/VendorFormPage'
import VendorListPage from './pages/vendors/VendorListPage'

// The route table: which page renders for which URL.
// Routes nested inside <AppLayout> render in its <Outlet />, so every page
// shares the same sidebar and top bar.
function App() {
  return (
    <Routes>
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
        <Route path="expenses" element={<ComingSoonPage title="Expenses" />} />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  )
}

export default App
