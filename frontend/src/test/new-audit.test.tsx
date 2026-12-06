import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthGatekeeperProvider } from '../components/gate/AuthGatekeeper';
import { NewAuditPage } from '../pages/audits/NewAuditPage';

function renderPage() {
  return render(
    <MemoryRouter>
      <AuthGatekeeperProvider>
        <NewAuditPage />
      </AuthGatekeeperProvider>
    </MemoryRouter>,
  );
}

beforeEach(() => {
  window.localStorage.clear();
});

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('NewAuditPage', () => {
  it('shows a validation message for an invalid URL and does not call the API', async () => {
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();

    renderPage();
    await user.type(screen.getByLabelText(/page url/i), 'not a valid url');
    await user.click(screen.getByRole('button', { name: /run audit/i }));

    expect(screen.getByText(/enter a valid absolute url/i)).toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('rejects non-http(s) schemes', async () => {
    vi.stubGlobal('fetch', vi.fn());
    const user = userEvent.setup();

    renderPage();
    await user.type(screen.getByLabelText(/page url/i), 'ftp://example.com/file');
    await user.click(screen.getByRole('button', { name: /run audit/i }));

    expect(screen.getByText(/only http:\/\/ and https:\/\/ urls can be audited/i)).toBeInTheDocument();
  });

  it('renders the backend error message and code when the request is rejected', async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: false,
      status: 400,
      text: async () =>
        JSON.stringify({
          error: {
            code: 'URL_NOT_ALLOWED',
            message: 'URL failed validation: private hosts cannot be audited.',
            path: '/api/audits',
            timestamp: '2026-10-15T09:30:00Z',
          },
        }),
    });
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();

    renderPage();
    await user.type(screen.getByLabelText(/page url/i), 'https://localhost/admin');
    await user.click(screen.getByRole('button', { name: /run audit/i }));

    expect(await screen.findByText('URL failed validation: private hosts cannot be audited.')).toBeInTheDocument();
    expect(screen.getByText('URL_NOT_ALLOWED')).toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });
});
