import { clearAccessToken, getAccessToken, notifyUnauthorized, setAccessToken } from '../auth/sessionToken';
import type { TokenResponse } from '../auth/types';
import { ApiError, invalidJsonError, networkError, parseErrorBody } from './errors';

/**
 * Single typed `fetch` wrapper for the whole app.
 *
 * - Base URL from `VITE_API_BASE_URL` (default `/api`).
 * - Sends `Authorization: Bearer` when an in-memory access token is set.
 * - `credentials: 'include'` so the HttpOnly refresh cookie is sent to `/api/auth/*`.
 * - On 401 (except auth bootstrap calls), tries one `/auth/refresh` then retries.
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
  /** Skip the 401 → refresh → retry loop (login/register/refresh themselves). */
  skipAuthRefresh?: boolean;
}

let refreshInFlight: Promise<boolean> | null = null;

async function tryRefreshAccessToken(signal?: AbortSignal): Promise<boolean> {
  if (refreshInFlight) return refreshInFlight;
  refreshInFlight = (async () => {
    try {
      const url = `${getBaseUrl()}/auth/refresh`;
      const response = await fetch(url, {
        method: 'POST',
        credentials: 'include',
        signal,
      });
      if (!response.ok) {
        clearAccessToken();
        return false;
      }
      const body = (await response.json()) as TokenResponse;
      if (!body?.accessToken) {
        clearAccessToken();
        return false;
      }
      setAccessToken(body.accessToken);
      return true;
    } catch {
      clearAccessToken();
      return false;
    } finally {
      refreshInFlight = null;
    }
  })();
  return refreshInFlight;
}

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = 'GET', body, signal, timeoutMs = DEFAULT_TIMEOUT_MS, skipAuthRefresh = false } = options;
  const url = `${getBaseUrl()}${path.startsWith('/') ? path : `/${path}`}`;

  const execute = async (): Promise<Response> => {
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
      const headers: Record<string, string> = {};
      if (body !== undefined) {
        headers['Content-Type'] = 'application/json';
      }
      const token = getAccessToken();
      if (token) {
        headers.Authorization = `Bearer ${token}`;
      }

      return await fetch(url, {
        method,
        headers: Object.keys(headers).length > 0 ? headers : undefined,
        body: body === undefined ? undefined : JSON.stringify(body),
        signal: controller.signal,
        credentials: 'include',
      });
    } catch (error) {
      if (isAbort(error)) {
        if (timedOut) {
          throw networkError(
            path,
            `The request timed out after ${Math.round(timeoutMs / 1000)} seconds. The backend may still be starting or the audited page is slow.`,
          );
        }
        throw error;
      }
      throw networkError(path, 'Could not reach the backend. Check that it is running.');
    } finally {
      clearTimeout(timer);
      if (signal) {
        signal.removeEventListener('abort', onExternalAbort);
      }
    }
  };

  try {
    let response = await execute();

    if (response.status === 401 && !skipAuthRefresh) {
      const refreshed = await tryRefreshAccessToken(signal);
      if (refreshed) {
        response = await execute();
      } else {
        notifyUnauthorized();
      }
    }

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
      throw error;
    }
    throw networkError(path, 'Could not reach the backend. Check that it is running.');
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
