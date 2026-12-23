import { render } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import LocationProbe from './LocationProbe'

/**
 * Renders `routes` (an array of { path, element }) inside an in-memory router that starts at `url`.
 * MemoryRouter keeps the history in memory instead of the address bar, which jsdom does not have.
 * A hidden <output data-testid="location"> shows the current URL and navigation message,
 * so tests can check where a page navigated to.
 */
export function renderWithRouter(url, routes) {
  return render(
    <MemoryRouter initialEntries={[url]}>
      <Routes>
        {routes.map(({ path, element }) => (
          <Route key={path} path={path} element={element} />
        ))}
      </Routes>
      <LocationProbe />
    </MemoryRouter>,
  )
}

