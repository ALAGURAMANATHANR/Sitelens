import { describe, expect, it, vi } from 'vitest';
import { api } from '../services/api/endpoints';
import { ApiError } from '../services/api/errors';
import { waitForKeywordCheck } from '../services/api/keywordJobs';
import type { KeywordCheckJobResponse, KeywordRankResponse } from '../types/api';

function job(overrides: Partial<KeywordCheckJobResponse>): KeywordCheckJobResponse {
  return {
    jobId: 'job-1',
    status: 'QUEUED',
    keywordKey: 'k_test',
    createdAt: '2026-10-15T09:30:00Z',
    startedAt: null,
    completedAt: null,
    result: null,
    error: null,
    ...overrides,
  };
}

describe('waitForKeywordCheck', () => {
  it('polls until the job succeeds and returns its result', async () => {
    const result = { position: 3, found: true } as KeywordRankResponse;
    const poll = vi.spyOn(api, 'keywordCheckJob').mockResolvedValue(
      job({
        status: 'SUCCEEDED',
        completedAt: '2026-10-15T09:30:01Z',
        result,
      }),
    );

    await expect(waitForKeywordCheck(job({}), { intervalMs: 0 })).resolves.toBe(result);
    expect(poll).toHaveBeenCalledWith('job-1', undefined);
  });

  it('throws the structured provider error from a failed job', async () => {
    vi.spyOn(api, 'keywordCheckJob').mockResolvedValue(
      job({
        status: 'FAILED',
        completedAt: '2026-10-15T09:30:01Z',
        error: {
          code: 'PROVIDER_NOT_CONFIGURED',
          message: 'SerpApi is not configured.',
          details: { provider: 'serpapi', missingProperties: ['SERP_API_KEY'] },
        },
      }),
    );

    const failure = await waitForKeywordCheck(job({}), { intervalMs: 0 }).catch((error: unknown) => error);

    expect(failure).toBeInstanceOf(ApiError);
    expect(failure).toMatchObject({
      code: 'PROVIDER_NOT_CONFIGURED',
      status: 503,
      message: 'SerpApi is not configured.',
      details: { provider: 'serpapi', missingProperties: ['SERP_API_KEY'] },
    });
  });
});
