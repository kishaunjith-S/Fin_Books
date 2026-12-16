# 005: Vite dev proxy instead of CORS configuration

Date: 2026-12-16 · Status: Accepted

## Context
In development the frontend is served from `localhost:5173` and the backend from `localhost:8080`. Browsers block a page from reading responses from a different origin unless the server allows it (CORS).

## Decision
The frontend calls relative URLs (`/api/...`). The Vite dev server forwards `/api/*` to `http://localhost:8080` (`frontend/vite.config.js`). The backend has no CORS configuration.

## Consequences
- No cross-origin requests in development, so no CORS errors and no backend changes.
- Mirrors production, where one domain will serve the frontend and route `/api` to the backend.
- If the frontend and backend are ever deployed on different domains, the backend will need an explicit CORS configuration listing the allowed origin.
