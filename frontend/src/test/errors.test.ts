import { describe, expect, it, vi } from 'vitest';
import { ApiError, networkError, parseErrorBody } from '../services/api/errors';
import { request } from '../services/api/client';

describe('parseErrorBody', () => {
  it('parses the contract error JSON into an ApiError', () => {
    const body = {
      error: {
        code: 'PROVIDER_NOT_CONFIGURED',
        message: 'DataForSEO credentials are not configured.',
        path: '/api/domain-rating',
        timestamp: '2026-10-15T09:30:00Z',
        details: { missingProperties: ['DATAFORSEO_LOGIN', 'DATAFORSEO_PASSWORD'] },
      },
    };

    const error = parseErrorBody(503, body);

    expect(error).toBeInstanceOf(ApiError);
    expect(error.code).toBe('PROVIDER_NOT_CONFIGURED');
    expect(error.message).toBe('DataForSEO credentials are not configured.');
    expect(error.path).toBe('/api/domain-rating');
    expect(error.timestamp).toBe('2026-10-15T09:30:00Z');
    expect(error.status).toBe(503);
    expect(error.details).toEqual({ missingProperties: ['DATAFORSEO_LOGIN', 'DATAFORSEO_PASSWORD'] });
  });

  it('falls back to a status-based code when the body is not the contract shape', () => {
    const error = parseErrorBody(404, { unexpected: true }, '/api/audits/xyz');

    expect(error.code).toBe('NOT_FOUND');
    expect(error.status).toBe(404);
    expect(error.path).toBe('/api/audits/xyz');
    expect(error.message).toContain('404');
  });

  it('marks client-side network failures with the NETWORK code', () => {
    const error = networkError('/api/overview', 'Could not reach the backend.');
    expect(error.code).toBe('NETWORK');
    expect(error.status).toBe(0);
  });
});

describe('request', () => {
  it('maps a failed fetch to a NETWORK ApiError', async () => {
    const fetchMock = vi.fn().mockRejectedValue(new TypeError('Failed to fetch'));
    vi.stubGlobal('fetch', fetchMock);

    await expect(request('/overview')).rejects.toMatchObject({ code: 'NETWORK', status: 0 });

    vi.unstubAllGlobals();
  });

  it('surfaces the contract error body for non-2xx responses', async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: false,
      status: 429,
      text: async () =>
        JSON.stringify({
          error: {
            code: 'RATE_LIMITED',
            message: 'Per-IP rate limit exceeded.',
            path: '/api/audits',
            timestamp: '2026-10-15T09:30:00Z',
          },
        }),
    });
    vi.stubGlobal('fetch', fetchMock);

    await expect(request('/audits')).rejects.toMatchObject({
      code: 'RATE_LIMITED',
      status: 429,
      message: 'Per-IP rate limit exceeded.',
    });

    vi.unstubAllGlobals();
  });
});
