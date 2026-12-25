import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router'
import './index.css'
import App from './App.jsx'
import AuthProvider from './auth/AuthProvider'
import ThemeProvider from './theme/ThemeProvider'
import { startMonitoring } from './monitoring'

// BrowserRouter keeps the UI in sync with the address bar (/customers, /vendors, ...)
// without reloading the page. ThemeProvider holds the Appearance choices (light/dark, accent ...);
// AuthProvider shares the logged-in user with every page.
createRoot(document.getElementById('root')).render(
  <StrictMode>
    <ThemeProvider>
      <BrowserRouter>
        <AuthProvider>
          <App />
        </AuthProvider>
      </BrowserRouter>
    </ThemeProvider>
  </StrictMode>,
)

// Error alerts on the live site only (a no-op without a DSN); loaded after the first render.
startMonitoring()
