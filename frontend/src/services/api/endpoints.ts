import { request } from './client';
import type {
  AiVisibilityRequest,
  AiVisibilityResponse,
  AuditListResponse,
  AuditReport,
  CompetitorBenchmarkRequest,
  CompetitorBenchmarkResponse,
  CreateAuditRequest,
  DomainRatingRequest,
  DomainRatingResponse,
  HealthResponse,
  KeywordCheckJobResponse,
  KeywordHistoryResponse,
  KeywordRankRequest,
  KeywordRankResponse,
  KeywordsListResponse,
  McpManifestResponse,
  OverviewResponse,
  ProvidersResponse,
  SecurityScanRequest,
  SecurityScanResponse,
} from '../../types/api';

/** Thin typed wrappers around every endpoint in docs/API.md. */
export const api = {
  health: (signal?: AbortSignal) => request<HealthResponse>('/health', { signal, timeoutMs: 8_000 }),

  providers: (signal?: AbortSignal) => request<ProvidersResponse>('/providers', { signal }),

  overview: (signal?: AbortSignal) => request<OverviewResponse>('/overview', { signal }),

  listAudits: (page = 0, size = 20, signal?: AbortSignal) =>
    request<AuditListResponse>(`/audits?page=${page}&size=${size}`, { signal }),

  getAudit: (id: string, signal?: AbortSignal) =>
    request<AuditReport>(`/audits/${encodeURIComponent(id)}`, { signal }),

  createAudit: (payload: CreateAuditRequest, signal?: AbortSignal) =>
    request<AuditReport>('/audits', { method: 'POST', body: payload, signal }),

  domainRating: (payload: DomainRatingRequest, signal?: AbortSignal) =>
    request<DomainRatingResponse>('/domain-rating', { method: 'POST', body: payload, signal }),

  securityScan: (payload: SecurityScanRequest, signal?: AbortSignal) =>
    request<SecurityScanResponse>('/security/scan', {
      method: 'POST',
      body: payload,
      signal,
      timeoutMs: 90_000,
    }),

  keywordRank: (payload: KeywordRankRequest, signal?: AbortSignal) =>
    request<KeywordRankResponse>('/keyword-rank', { method: 'POST', body: payload, signal }),

  /** Enqueues a rank check and returns a pollable job. */
  checkKeywordNow: (payload: KeywordRankRequest, signal?: AbortSignal) =>
    request<KeywordCheckJobResponse>('/keywords/check-now', { method: 'POST', body: payload, signal }),

  keywordCheckJob: (jobId: string, signal?: AbortSignal) =>
    request<KeywordCheckJobResponse>(`/keywords/check-now/${encodeURIComponent(jobId)}`, { signal }),

  listKeywords: (signal?: AbortSignal) => request<KeywordsListResponse>('/keywords', { signal }),

  keywordHistory: (keywordKey: string, signal?: AbortSignal) =>
    request<KeywordHistoryResponse>(`/keywords/${encodeURIComponent(keywordKey)}/history`, { signal }),

  aiVisibility: (payload: AiVisibilityRequest, signal?: AbortSignal) =>
    request<AiVisibilityResponse>('/ai-visibility', {
      method: 'POST',
      body: payload,
      signal,
      timeoutMs: 90_000,
    }),

  benchmarkCompetitors: (payload: CompetitorBenchmarkRequest, signal?: AbortSignal) =>
    request<CompetitorBenchmarkResponse>('/competitors/benchmark', {
      method: 'POST',
      body: payload,
      signal,
      timeoutMs: 180_000,
    }),

  mcpManifest: (signal?: AbortSignal) =>
    request<McpManifestResponse>('/mcp/manifest', { signal, timeoutMs: 10_000 }),
};
