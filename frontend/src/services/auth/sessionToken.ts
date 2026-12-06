/**
 * In-memory access JWT. Never persisted to localStorage.
 * Refresh tokens stay in the HttpOnly `refresh_token` cookie (path `/api/auth`).
 */

let accessToken: string | null = null;
let unauthorizedHandler: (() => void) | null = null;

export function getAccessToken(): string | null {
  return accessToken;
}

export function setAccessToken(token: string | null): void {
  accessToken = token;
}

export function clearAccessToken(): void {
  accessToken = null;
}

/** Called by AuthProvider so the API client can force a logout UI after refresh fails. */
export function setUnauthorizedHandler(handler: (() => void) | null): void {
  unauthorizedHandler = handler;
}

export function notifyUnauthorized(): void {
  unauthorizedHandler?.();
}
