import { useCallback, useEffect, useState } from 'react';
import { RefreshCw, ServerOff, ShieldAlert } from 'lucide-react';
import type { AsyncState } from '../../state/useAsync';
import type { HealthResponse } from '../../types/api';
import { cn } from '../../utils/utils';
import { Button } from '../ui/button';

export type BackendConnectionStatus = 'connecting' | 'online' | 'offline' | 'degraded';

export interface BackendConnection {
  status: BackendConnectionStatus;
  /** Number of automatic reconnect attempts since the last successful check. */
  attempt: number;
  /** Seconds until the next automatic retry, or null when no retry is scheduled. */
  retryIn: number | null;
  retryNow: () => void;
}

const RETRY_DELAYS_SECONDS = [3, 5, 8, 12, 15] as const;

/**
 * Turns the `/api/health` result into a resilient connection state.
 *
 * Transient network failures retry automatically with a bounded backoff while
 * the manual `retryNow` action resets the backoff. A reachable backend with a
 * non-UP health response is reported separately as `degraded` rather than being
 * mistaken for an offline API.
 */
export function useBackendConnection(health: AsyncState<HealthResponse>): BackendConnection {
  const [attempt, setAttempt] = useState(0);
  const [retryIn, setRetryIn] = useState<number | null>(null);

  const networkFailure = health.status === 'error' && health.error?.code === 'NETWORK';
  const status: BackendConnectionStatus =
    health.status === 'success'
      ? 'online'
      : health.status === 'error'
        ? networkFailure
          ? 'offline'
          : 'degraded'
        : 'connecting';

  useEffect(() => {
    if (!networkFailure) {
      setRetryIn(null);
      if (health.status === 'success') setAttempt(0);
      return;
    }

    const delay = RETRY_DELAYS_SECONDS[Math.min(attempt, RETRY_DELAYS_SECONDS.length - 1)];
    const startedAt = Date.now();
    setRetryIn(delay);

    const countdown = window.setInterval(() => {
      const elapsed = Math.floor((Date.now() - startedAt) / 1000);
      setRetryIn(Math.max(0, delay - elapsed));
    }, 500);

    const retryTimer = window.setTimeout(() => {
      setAttempt((value) => value + 1);
      health.refresh();
    }, delay * 1000);

    return () => {
      window.clearInterval(countdown);
      window.clearTimeout(retryTimer);
    };
  }, [networkFailure, attempt, health.refresh, health.status]);

  const retryNow = useCallback(() => {
    setAttempt(0);
    setRetryIn(null);
    health.refresh();
  }, [health.refresh]);

  return { status, attempt, retryIn, retryNow };
}

const TONE = {
  offline: {
    panel: 'border-danger bg-danger-bg',
    icon: 'bg-card text-danger',
    title: 'Backend unavailable',
  },
  degraded: {
    panel: 'border-warning bg-warning-bg',
    icon: 'bg-card text-warning',
    title: 'Backend reachable, database unavailable',
  },
  connecting: {
    panel: 'border-primary bg-primary-bg',
    icon: 'bg-card text-primary',
    title: 'Reconnecting to the backend…',
  },
} as const;

export interface BackendStatusBannerProps {
  connection: BackendConnection;
}

/**
 * Global connection banner. It stays out of the way while the first health
 * check runs, then explains outages and reconnects with a visible countdown.
 */
export function BackendStatusBanner({ connection }: BackendStatusBannerProps): JSX.Element | null {
  const { status, attempt, retryIn, retryNow } = connection;
  const reconnecting = status === 'connecting' && attempt > 0;
  if (status === 'online' || (status === 'connecting' && !reconnecting)) return null;

  const toneKey = status === 'offline' ? 'offline' : status === 'degraded' ? 'degraded' : 'connecting';
  const tone = TONE[toneKey];
  const Icon = status === 'offline' ? ServerOff : status === 'degraded' ? ShieldAlert : RefreshCw;
  const detail =
    status === 'offline'
      ? 'The API did not respond. It may still be starting, or the dev proxy cannot reach port 8081.'
      : status === 'degraded'
        ? 'The API responded, but its health check is not UP. Provider and audit data may be unavailable.'
        : 'Retry in progress. Waiting for the health check to finish…';

  return (
    <div
      role="status"
      aria-live="polite"
      className={cn('flex flex-col gap-3 rounded-2xl border p-4 sm:flex-row sm:items-center', tone.panel)}
    >
      <span className={cn('flex h-9 w-9 shrink-0 items-center justify-center rounded-xl shadow-sm', tone.icon)}>
        <Icon aria-hidden="true" className={cn('h-4 w-4', status === 'connecting' && 'animate-spin')} />
      </span>
      <div className="min-w-0 flex-1">
        <p className="text-sm font-semibold text-foreground">{tone.title}</p>
        <p className="mt-0.5 text-xs leading-relaxed text-muted">{detail}</p>
      </div>
      <div className="flex shrink-0 items-center gap-2">
        {status === 'offline' && retryIn !== null && (
          <span className="text-xs font-medium tabular-nums text-muted">
            {retryIn > 0 ? `Retrying in ${retryIn}s` : 'Retrying now…'}
          </span>
        )}
        <Button variant="secondary" size="sm" onClick={retryNow} disabled={status === 'connecting'}>
          <RefreshCw aria-hidden="true" className={cn('h-3.5 w-3.5', status === 'connecting' && 'animate-spin')} />
          {status === 'connecting' ? 'Checking…' : 'Retry now'}
        </Button>
      </div>
    </div>
  );
}
