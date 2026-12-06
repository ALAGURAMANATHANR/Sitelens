import { useState } from 'react';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it } from 'vitest';
import { AuthGatekeeperProvider, useAuthGatekeeper } from '../components/gate/AuthGatekeeper';

function Harness(): JSX.Element {
  const { gate, remaining, openSignUp } = useAuthGatekeeper();
  const [runs, setRuns] = useState(0);
  return (
    <div>
      <p>Runs: {runs}</p>
      <p>Remaining: {remaining}</p>
      <button type="button" onClick={() => void gate(() => setRuns((current) => current + 1))}>
        Run analysis
      </button>
      <button type="button" onClick={openSignUp}>
        Open account
      </button>
    </div>
  );
}

function renderHarness() {
  return render(
    <AuthGatekeeperProvider>
      <Harness />
    </AuthGatekeeperProvider>,
  );
}

beforeEach(() => {
  window.localStorage.clear();
});

describe('AuthGatekeeperProvider', () => {
  it('allows three analyses and shows sign-up after the third run', async () => {
    const user = userEvent.setup();
    renderHarness();

    await user.click(screen.getByRole('button', { name: /run analysis/i }));
    await user.click(screen.getByRole('button', { name: /run analysis/i }));
    await user.click(screen.getByRole('button', { name: /run analysis/i }));

    expect(screen.getByText('Runs: 3')).toBeInTheDocument();
    expect(screen.getByText('Remaining: 0')).toBeInTheDocument();
    expect(await screen.findByRole('dialog')).toBeInTheDocument();
    expect(screen.getByText(/free analyses complete/i)).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: /keep the momentum going/i })).toBeInTheDocument();
  });

  it('blocks the fourth run and persists the local usage state', async () => {
    const user = userEvent.setup();
    const view = renderHarness();

    for (let index = 0; index < 3; index += 1) {
      await user.click(screen.getByRole('button', { name: /run analysis/i }));
    }
    await user.click(screen.getByRole('button', { name: /close sign-up dialog/i }));
    await user.click(screen.getByRole('button', { name: /run analysis/i }));

    expect(screen.getByText('Runs: 3')).toBeInTheDocument();
    expect(await screen.findByRole('dialog')).toBeInTheDocument();

    view.unmount();
    renderHarness();
    expect(screen.getByText('Remaining: 0')).toBeInTheDocument();
  });
});
