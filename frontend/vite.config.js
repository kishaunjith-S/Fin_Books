import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  // tailwindcss() scans the source files for class names like "bg-white"
  // and generates only the CSS those classes need.
  plugins: [react(), tailwindcss()],
  build: {
    rolldownOptions: {
      output: {
        // React, React Router and Axios change only when we upgrade them, so they go in a file
        // of their own: after a deploy, returning visitors keep it cached and download only
        // our (much smaller) code again. Each page is already its own file (lazy routes in App.jsx).
        advancedChunks: {
          groups: [{ name: 'vendor', test: /node_modules[\\/](react|react-dom|react-router|scheduler|axios)[\\/]/ }],
        },
      },
    },
  },
  server: {
    port: 5173,
    // During development, the browser only talks to Vite (localhost:5173).
    // Vite forwards any request starting with /api to Spring Boot, so the
    // browser never makes a cross-origin call and CORS never comes up.
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
  // Vitest reads this block. jsdom is a browser simulated in Node, so components
  // can render without a real browser.
  test: {
    environment: 'jsdom',
    setupFiles: './src/test/setup.js',
  },
})
