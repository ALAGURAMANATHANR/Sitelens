import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthGatekeeperProvider } from '../components/gate/AuthGatekeeper';
import { CompetitorsPage } from '../pages/competitors/CompetitorsPage';

beforeEach(() => {
  window.localStorage.clear();
});

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('CompetitorsPage', () => {
  it('requires at least one competitor before running audits', async () => {
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();

    render(
      <MemoryRouter>
        <AuthGatekeeperProvider>
          <CompetitorsPage />
        </AuthGatekeeperProvider>
      </MemoryRouter>,
    );

    await user.type(screen.getByLabelText(/primary site/i), 'https://example.com');
    await user.click(screen.getByRole('button', { name: /run comparison/i }));

    expect(screen.getByText(/add at least one competitor url/i)).toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('rejects duplicate sites before calling the API', async () => {
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();

    render(
      <MemoryRouter>
        <AuthGatekeeperProvider>
          <CompetitorsPage />
        </AuthGatekeeperProvider>
      </MemoryRouter>,
    );

    await user.type(screen.getByLabelText(/primary site/i), 'https://example.com/');
    await user.type(screen.getByLabelText(/competitor 1/i), 'https://example.com');
    await user.click(screen.getByRole('button', { name: /run comparison/i }));

    expect(screen.getByText(/use a unique url for each site/i)).toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalled();
  });
});
