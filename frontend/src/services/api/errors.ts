/**
 * Normalized API errors following the `docs/API.md` error contract.
 * The backend wraps errors as `{ error: { code, message, path, timestamp, details? } }`;
 * everything (including network failures) is surfaced to the UI as an `ApiError`.
 */

export const ERROR_CODES = [
  'INVALID_REQUEST',
  'URL_NOT_ALLOWED',
  'UPSTREAM_FETCH_FAILED',
  'NOT_FOUND',
  'RATE_LIMITED',
  'AUTHENTICATION_REQUIRED',
  'AUTHENTICATION_FAILED',
  'PROVIDER_NOT_CONFIGURED',
  'PROVIDER_TIMEOUT',
  'PROVIDER_QUOTA_EXCEEDED',
  'PROVIDER_ERROR',
  'INTERNAL',
  // Client-side codes (never sent by the backend).
  'NETWORK',
  'INVALID_RESPONSE',
] as const;

export type ApiErrorCode = (typeof ERROR_CODES)[number] | (string & {});

export interface ApiErrorInit {
  code: string;
  message: string;
  path: string;
  timestamp: string;
  details?: unknown;
  status: number;
}

export class ApiError extends Error {
  readonly code: string;
  readonly path: string;
  readonly timestamp: string;
  readonly details: unknown;
  readonly status: number;

  constructor(init: ApiErrorInit) {
    super(init.message);
    this.name = 'ApiError';
    this.code = init.code;
    this.path = init.path;
    this.timestamp = init.timestamp;
    this.details = init.details;
    this.status = init.status;
  }
}

export function isApiError(value: unknown): value is ApiError {
  return value instanceof ApiError;
}

const STATUS_FALLBACK_CODES: Record<number, string> = {
  400: 'INVALID_REQUEST',
  401: 'AUTHENTICATION_REQUIRED',
  403: 'AUTHENTICATION_FAILED',
  404: 'NOT_FOUND',
  413: 'INVALID_REQUEST',
  429: 'RATE_LIMITED',
  500: 'INTERNAL',
  502: 'UPSTREAM_FETCH_FAILED',
  503: 'PROVIDER_NOT_CONFIGURED',
  504: 'PROVIDER_TIMEOUT',
};

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null;
}

/**
 * Parses a (possibly malformed) error response body into an `ApiError`.
 * Falls back to status-based codes when the body does not match the contract.
 */
export function parseErrorBody(status: number, body: unknown, path = ''): ApiError {
  const timestamp = new Date().toISOString();

  if (isRecord(body) && isRecord(body.error)) {
    const { code, message, path: errorPath, timestamp: errorTimestamp, details } = body.error;
    return new ApiError({
      code: typeof code === 'string' && code.length > 0 ? code : STATUS_FALLBACK_CODES[status] ?? 'INTERNAL',
      message: typeof message === 'string' && message.length > 0 ? message : `Request failed with status ${status}.`,
      path: typeof errorPath === 'string' ? errorPath : path,
      timestamp: typeof errorTimestamp === 'string' ? errorTimestamp : timestamp,
      details,
      status,
    });
  }

  return new ApiError({
    code: STATUS_FALLBACK_CODES[status] ?? 'INTERNAL',
    message: `Request failed with status ${status}.`,
    path,
    timestamp,
    status,
  });
}

/** Creates the client-side `NETWORK` error used for fetch failures and timeouts. */
export function networkError(path: string, message: string): ApiError {
  return new ApiError({
    code: 'NETWORK',
    message,
    path,
    timestamp: new Date().toISOString(),
    status: 0,
  });
}

/** Creates the client-side error used when a 2xx response is not valid JSON. */
export function invalidJsonError(path: string, message: string): ApiError {
  return new ApiError({
    code: 'INVALID_RESPONSE',
    message,
    path,
    timestamp: new Date().toISOString(),
    status: 200,
  });
}

/** Wraps any thrown value into an `ApiError` (passing existing ones through). */
export function toApiError(value: unknown, path = ''): ApiError {
  if (isApiError(value)) return value;
  const message = value instanceof Error ? value.message : String(value);
  return new ApiError({
    code: 'INTERNAL',
    message,
    path,
    timestamp: new Date().toISOString(),
    status: 0,
  });
}

/** True for aborts triggered by our own AbortController (unmount / refresh). */
export function isAbortError(value: unknown): boolean {
  return value instanceof Error && value.name === 'AbortError';
}

/** Human-readable explanation per contract error code. */
export function describeErrorCode(code: string): string | null {
  switch (code) {
    case 'INVALID_REQUEST':
      return 'The request was rejected as invalid.';
    case 'URL_NOT_ALLOWED':
      return 'The URL failed validation (private host, unsupported scheme or blocked port).';
    case 'UPSTREAM_FETCH_FAILED':
      return 'The audited website could not be fetched.';
    case 'NOT_FOUND':
      return 'The requested resource does not exist.';
    case 'RATE_LIMITED':
      return 'Too many requests — please wait a moment and try again.';
    case 'AUTHENTICATION_REQUIRED':
      return 'Sign in to continue.';
    case 'AUTHENTICATION_FAILED':
      return 'Authentication failed. Sign in again.';
    case 'PROVIDER_NOT_CONFIGURED':
      return 'Provider credentials are not configured on the backend.';
    case 'PROVIDER_TIMEOUT':
      return 'The external provider timed out.';
    case 'PROVIDER_QUOTA_EXCEEDED':
      return 'The external provider reported quota or credit exhaustion.';
    case 'PROVIDER_ERROR':
      return 'The external provider returned an error.';
    case 'NETWORK':
      return 'Could not reach the backend. Is it running?';
    case 'INVALID_RESPONSE':
      return 'The backend returned an unexpected response.';
    case 'INTERNAL':
      return 'An unexpected server error occurred.';
    default:
      return null;
  }
}
