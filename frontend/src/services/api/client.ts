import { ApiError, invalidJsonError, networkError, parseErrorBody } from './errors';

/**
 * Single typed `fetch` wrapper for the whole app.
 *
 * - Base URL from `VITE_API_BASE_URL` (default `/api`). The default stays
 *   same-origin so the Vite dev/preview proxy and the production nginx proxy can
 *   forward requests without browser CORS. Provider credentials never live in
 *   the frontend, only this setting.
 * - 60s timeout via AbortController; caller signals abort previous requests.
 * - Errors are normalized into `ApiError` (`{error:{...}}` contract or NETWORK).
 */

const DEFAULT_BASE_URL = '/api';
const DEFAULT_TIMEOUT_MS = 60_000;

export function getBaseUrl(): string {
  const configured = import.meta.env.VITE_API_BASE_URL;
  if (typeof configured === 'string' && configured.trim().length > 0) {
    return configured.replace(/\/+$/, '');
  }
  return DEFAULT_BASE_URL;
}

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  body?: unknown;
  signal?: AbortSignal;
  timeoutMs?: number;
}

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = 'GET', body, signal, timeoutMs = DEFAULT_TIMEOUT_MS } = options;
  const url = `${getBaseUrl()}${path.startsWith('/') ? path : `/${path}`}`;

  const controller = new AbortController();
  const onExternalAbort = () => controller.abort();
  if (signal) {
    if (signal.aborted) {
      throw abortException();
    }
    signal.addEventListener('abort', onExternalAbort, { once: true });
  }

  let timedOut = false;
  const timer = setTimeout(() => {
    timedOut = true;
    controller.abort();
  }, timeoutMs);

  try {
    const response = await fetch(url, {
      method,
      headers: body === undefined ? undefined : { 'Content-Type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body),
      signal: controller.signal,
    });

    const text = await response.text();
    let parsed: unknown = undefined;
    if (text.length > 0) {
      try {
        parsed = JSON.parse(text);
      } catch {
        if (response.ok) {
          throw invalidJsonError(path, 'The backend returned a non-JSON response.');
        }
        parsed = undefined;
      }
    }

    if (!response.ok) {
      throw parseErrorBody(response.status, parsed, path);
    }

    if (text.length === 0) {
      return undefined as T;
    }
    if (parsed === undefined) {
      throw invalidJsonError(path, 'The backend returned a non-JSON response.');
    }
    return parsed as T;
  } catch (error) {
    if (error instanceof ApiError) {
      throw error;
    }
    if (isAbort(error)) {
      if (timedOut) {
        throw networkError(
          path,
          `The request timed out after ${Math.round(timeoutMs / 1000)} seconds. The backend may still be starting or the audited page is slow.`,
        );
      }
      throw error; // caller-initiated abort — handled by useAsync
    }
    throw networkError(path, 'Could not reach the backend. Check that it is running.');
  } finally {
    clearTimeout(timer);
    if (signal) {
      signal.removeEventListener('abort', onExternalAbort);
    }
  }
}

function abortException(): Error {
  const error = new Error('The operation was aborted.');
  error.name = 'AbortError';
  return error;
}

function isAbort(error: unknown): boolean {
  return error instanceof Error && error.name === 'AbortError';
}
