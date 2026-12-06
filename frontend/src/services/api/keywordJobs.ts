import type { KeywordCheckJobResponse, KeywordRankResponse } from '../../types/api';
import { api } from './endpoints';
import { ApiError } from './errors';

/**
 * Polls an asynchronous rank-check job until it succeeds, fails or times out.
 *
 * The backend returns `202` immediately and exposes the terminal result through the
 * job endpoint. Polling stays client-side so the UI needs no WebSocket or SSE
 * infrastructure while the local job registry is in-process.
 */

const TERMINAL = new Set(['SUCCEEDED', 'FAILED']);

const STATUS_BY_CODE: Record<string, number> = {
  INVALID_REQUEST: 400,
  URL_NOT_ALLOWED: 400,
  NOT_FOUND: 404,
  RATE_LIMITED: 429,
  PROVIDER_NOT_CONFIGURED: 503,
  PROVIDER_TIMEOUT: 504,
  PROVIDER_QUOTA_EXCEEDED: 429,
  PROVIDER_ERROR: 502,
  INTERNAL: 500,
};

export interface WaitForKeywordCheckOptions {
  signal?: AbortSignal;
  intervalMs?: number;
  timeoutMs?: number;
}

function jobError(job: KeywordCheckJobResponse): ApiError {
  const failure = job.error;
  return new ApiError({
    code: failure?.code ?? 'INTERNAL',
    message: failure?.message ?? 'The rank check failed.',
    path: `/api/keywords/check-now/${job.jobId}`,
    timestamp: job.completedAt ?? new Date().toISOString(),
    details: failure?.details ?? undefined,
    status: STATUS_BY_CODE[failure?.code ?? 'INTERNAL'] ?? 0,
  });
}

function sleep(ms: number, signal?: AbortSignal): Promise<void> {
  return new Promise((resolve, reject) => {
    if (signal?.aborted) {
      reject(new DOMException('Aborted', 'AbortError'));
      return;
    }
    const timer = window.setTimeout(() => {
      signal?.removeEventListener('abort', onAbort);
      resolve();
    }, ms);
    const onAbort = () => {
      window.clearTimeout(timer);
      reject(new DOMException('Aborted', 'AbortError'));
    };
    signal?.addEventListener('abort', onAbort, { once: true });
  });
}

export async function waitForKeywordCheck(
  submitted: KeywordCheckJobResponse,
  options: WaitForKeywordCheckOptions = {},
): Promise<KeywordRankResponse> {
  const intervalMs = options.intervalMs ?? 700;
  const timeoutMs = options.timeoutMs ?? 90_000;
  const deadline = Date.now() + timeoutMs;
  let job = submitted;

  while (!TERMINAL.has(job.status)) {
    if (Date.now() >= deadline) {
      throw new ApiError({
        code: 'INTERNAL',
        message: 'The rank check is taking longer than expected. Refresh the page to see its result.',
        path: `/api/keywords/check-now/${job.jobId}`,
        timestamp: new Date().toISOString(),
        status: 0,
      });
    }
    await sleep(intervalMs, options.signal);
    job = await api.keywordCheckJob(job.jobId, options.signal);
  }

  if (job.status === 'SUCCEEDED') {
    if (!job.result) {
      throw new ApiError({
        code: 'INVALID_RESPONSE',
        message: 'The rank check succeeded without a result. Refresh the page and try again.',
        path: `/api/keywords/check-now/${job.jobId}`,
        timestamp: job.completedAt ?? new Date().toISOString(),
        status: 200,
      });
    }
    return job.result;
  }

  throw jobError(job);
}
