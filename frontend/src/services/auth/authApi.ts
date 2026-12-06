import { request } from '../api/client';
import type { AuthUser, MessageResponse, TokenResponse } from './types';

/** Auth endpoints — refresh/logout rely on the HttpOnly cookie (`credentials: include`). */
export const authApi = {
  register: (email: string, password: string, signal?: AbortSignal) =>
    request<AuthUser>('/auth/register', {
      method: 'POST',
      body: { email, password },
      signal,
      skipAuthRefresh: true,
    }),

  verifyEmail: (email: string, code: string, signal?: AbortSignal) =>
    request<void>('/auth/verify-email', {
      method: 'POST',
      body: { email, code },
      signal,
      skipAuthRefresh: true,
    }),

  resendVerification: (email: string, signal?: AbortSignal) =>
    request<MessageResponse>('/auth/verify-email/resend', {
      method: 'POST',
      body: { email },
      signal,
      skipAuthRefresh: true,
    }),

  login: (email: string, password: string, signal?: AbortSignal) =>
    request<TokenResponse>('/auth/login', {
      method: 'POST',
      body: { email, password },
      signal,
      skipAuthRefresh: true,
    }),

  refresh: (signal?: AbortSignal) =>
    request<TokenResponse>('/auth/refresh', {
      method: 'POST',
      signal,
      skipAuthRefresh: true,
    }),

  logout: (signal?: AbortSignal) =>
    request<void>('/auth/logout', {
      method: 'POST',
      signal,
      skipAuthRefresh: true,
    }),

  me: (signal?: AbortSignal) => request<AuthUser>('/auth/me', { signal }),
};
