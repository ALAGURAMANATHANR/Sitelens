import { act, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  BackendStatusBanner,
  useBackendConnection,
  type BackendConnection,
} from '../components/layout/BackendStatus';
import { ApiError, networkError } from '../services/api/errors';
import type { AsyncState } from '../state/useAsync';
import type { HealthResponse } from '../types/api';

function healthState(overrides: Partial<AsyncState<HealthResponse>> = {}): AsyncState<HealthResponse> {
  return {
    status: 'error',
    data: null,
    error: networkError('/api/health', 'Could not reach the backend.'),
    loading: false,
    refresh: vi.fn(),
    reload: vi.fn(),
    ...overrides,
  };
}

function ConnectionHarness({ health }: { health: AsyncState<HealthResponse> }): JSX.Element {
  const connection = useBackendConnection(health);
  return <span data-testid="connection">{`${connection.status}:${connection.retryIn ?? '-'}`}</span>;
}

afterEach(() => {
  vi.useRealTimers();
});

describe('BackendStatusBanner', () => {
  const retryNow = vi.fn();
  const base: BackendConnection = { status: 'offline', attempt: 0, retryIn: 3, retryNow };

  it('stays hidden while online and during the first connection attempt', () => {
    const { container, rerender } = render(
      <BackendStatusBanner connection={{ ...base, status: 'online', retryIn: null }} />,
    );
    expect(container).toBeEmptyDOMElement();

    rerender(<BackendStatusBanner connection={{ ...base, status: 'connecting', retryIn: null }} />);
    expect(container).toBeEmptyDOMElement();
  });

  it('explains an outage and exposes the retry countdown and action', async () => {
    const user = userEvent.setup();
    render(<BackendStatusBanner connection={base} />);

    expect(screen.getByText('Backend unavailable')).toBeInTheDocument();
    expect(screen.getByText('Retrying in 3s')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /retry now/i }));
    expect(retryNow).toHaveBeenCalledTimes(1);
  });

  it('distinguishes a reachable backend whose health check is not UP', () => {
    render(<BackendStatusBanner connection={{ ...base, status: 'degraded', retryIn: null }} />);
    expect(screen.getByText('Backend reachable, database unavailable')).toBeInTheDocument();
  });
});

describe('useBackendConnection', () => {
  it('retries a network failure automatically after the backoff delay', () => {
    vi.useFakeTimers();
    const refresh = vi.fn();
    render(<ConnectionHarness health={healthState({ refresh, reload: refresh })} />);

    expect(screen.getByTestId('connection')).toHaveTextContent('offline:3');

    act(() => {
      vi.advanceTimersByTime(3000);
    });

    expect(refresh).toHaveBeenCalledTimes(1);
    expect(screen.getByTestId('connection')).toHaveTextContent('offline:5');
  });

  it('reports a non-network health error as degraded instead of offline', () => {
    const error = new ApiError({
      code: 'INTERNAL',
      message: 'Health check failed.',
      path: '/api/health',
      timestamp: new Date().toISOString(),
      status: 500,
    });
    render(<ConnectionHarness health={healthState({ status: 'error', error })} />);
    expect(screen.getByTestId('connection')).toHaveTextContent('degraded');
  });
});
