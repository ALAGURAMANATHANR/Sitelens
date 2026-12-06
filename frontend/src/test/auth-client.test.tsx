import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { LoginPage } from '../pages/auth/LoginPage';
import { clearAccessToken, getAccessToken } from '../services/auth/sessionToken';
import { AuthProvider } from '../state/auth/AuthProvider';

function renderLogin() {
  return render(
    <MemoryRouter initialEntries={['/login']}>
      <AuthProvider>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/dashboard" element={<div>Workspace home</div>} />
          <Route path="/verify-email" element={<div>Verify email</div>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  );
}

beforeEach(() => {
  clearAccessToken();
});

afterEach(() => {
  vi.unstubAllGlobals();
  clearAccessToken();
});

describe('auth client', () => {
  it('stores the access token in memory after login and opens the workspace', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const url = String(input);
      if (url.endsWith('/auth/refresh') && init?.method === 'POST') {
        return {
          ok: false,
          status: 401,
          text: async () =>
            JSON.stringify({
              error: { code: 'AUTHENTICATION_REQUIRED', message: 'Authentication is required.', path: '/api/auth/refresh' },
            }),
        };
      }
      if (url.endsWith('/auth/login') && init?.method === 'POST') {
        return {
          ok: true,
          status: 200,
          text: async () =>
            JSON.stringify({
              accessToken: 'test-access-token',
              tokenType: 'Bearer',
              expiresIn: 900,
              user: { id: '11111111-1111-1111-1111-111111111111', email: 'user@example.com', createdAt: null },
            }),
        };
      }
      throw new Error(`Unexpected fetch: ${url}`);
    });
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();

    renderLogin();

    await waitFor(() => expect(screen.getByLabelText(/email/i)).toBeInTheDocument());
    await user.type(screen.getByLabelText(/email/i), 'user@example.com');
    await user.type(screen.getByLabelText(/password/i), 'Correct-horse-battery-42!');
    await user.click(screen.getByRole('button', { name: /sign in/i }));

    expect(await screen.findByText('Workspace home')).toBeInTheDocument();
    expect(getAccessToken()).toBe('test-access-token');
    expect(fetchMock).toHaveBeenCalledWith(
      expect.stringContaining('/auth/login'),
      expect.objectContaining({ credentials: 'include' }),
    );
  });
});
