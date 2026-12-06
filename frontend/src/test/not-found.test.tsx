import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { NotFoundPage } from '../pages/not-found';

function LocationProbe() {
  const location = useLocation();
  return (
    <div data-testid="location">
      {location.pathname}
      {location.search}
    </div>
  );
}

function renderNotFound(path = '/this-route-does-not-exist') {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="*" element={<NotFoundPage />} />
        <Route path="/audits/new" element={<LocationProbe />} />
        <Route path="/dashboard" element={<LocationProbe />} />
      </Routes>
    </MemoryRouter>,
  );
}

describe('NotFoundPage', () => {
  it('explains the missing route and offers primary destinations', () => {
    renderNotFound('/missing-page');

    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent(/isn’t in sitelens/i);
    expect(screen.getByText('/missing-page')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /back to home/i })).toHaveAttribute('href', '/');
    expect(screen.getByRole('link', { name: /open dashboard/i })).toHaveAttribute('href', '/dashboard');
    expect(screen.getByRole('link', { name: /site audit/i })).toHaveAttribute('href', '/audits/new');
  });

  it('starts an audit from the optional URL field', async () => {
    const user = userEvent.setup();
    renderNotFound();

    await user.type(screen.getByLabelText(/or audit a site url/i), 'example.com');
    await user.click(screen.getByRole('button', { name: /run audit/i }));

    expect(screen.getByTestId('location')).toHaveTextContent(
      '/audits/new?url=https%3A%2F%2Fexample.com&run=1',
    );
  });
});
