import { useCallback, useEffect, useRef, useState } from 'react';
import { type ApiError, isAbortError, toApiError } from '../services/api/errors';

export type AsyncStatus = 'idle' | 'loading' | 'success' | 'error';

export interface AsyncState<T> {
  /** Machine-readable lifecycle state used to pick loading / error / success UI. */
  status: AsyncStatus;
  data: T | null;
  error: ApiError | null;
  /** Convenience flag equivalent to `status === 'loading'`. */
  loading: boolean;
  /** Re-runs the loader (Topbar refresh, retry buttons, filter changes). */
  refresh: () => void;
  /** Alias of `refresh`, kept for callers that prefer the older name. */
  reload: () => void;
}

/**
 * Runs an async loader on mount (and whenever `deps` or a refresh changes) with
 * explicit loading / error / success states.
 *
 * The loader receives an `AbortSignal` that is aborted on unmount / re-run, so
 * in-flight requests are cancelled. Stale responses are discarded, guaranteeing
 * out-of-order completions never overwrite newer data.
 */
export function useAsync<T>(
  loader: (signal: AbortSignal) => Promise<T>,
  deps: readonly unknown[] = [],
): AsyncState<T> {
  const [status, setStatus] = useState<AsyncStatus>('loading');
  const [data, setData] = useState<T | null>(null);
  const [error, setError] = useState<ApiError | null>(null);
  const [token, setToken] = useState(0);

  const requestId = useRef(0);
  const loaderRef = useRef(loader);
  loaderRef.current = loader;

  useEffect(() => {
    const current = ++requestId.current;
    const controller = new AbortController();
    let active = true;

    setStatus('loading');
    setError(null);

    loaderRef
      .current(controller.signal)
      .then((result) => {
        if (!active || current !== requestId.current) return;
        setData(result);
        setError(null);
        setStatus('success');
      })
      .catch((cause: unknown) => {
        if (!active || current !== requestId.current) return;
        // Caller-initiated aborts (navigation / refresh) are not real errors.
        if (isAbortError(cause)) return;
        setData(null);
        setError(toApiError(cause));
        setStatus('error');
      });

    return () => {
      active = false;
      controller.abort();
    };
    // eslint-disable-next-line react-state/exhaustive-deps
  }, [...deps, token]);

  const refresh = useCallback(() => setToken((value) => value + 1), []);

  return {
    status,
    data,
    error,
    loading: status === 'loading',
    refresh,
    reload: refresh,
  };
}
