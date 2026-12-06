/**
 * Response types mirroring `docs/API.md` field-for-field, including nullables.
 */

/* ------------------------------------------------------------------ */
/* Shared primitives                                                   */
/* ------------------------------------------------------------------ */

export interface ApiErrorBody {
  error: {
    code: string;
    message: string;
    path: string;
    timestamp: string;
    details?: unknown;
  };
}

export type Freshness = 'live' | 'cached';

export type FindingSeverity = 'critical' | 'warning' | 'passed' | 'info' | 'unavailable';

/** Public Semrush-style issue tier. Notices never reduce the health score. */
export type FindingPriority = 'error' | 'warning' | 'notice' | 'passed' | 'unavailable';

export type FindingSource = 'static-html' | 'http' | 'pagespeed';

/**
 * Provenance of keyword-rank and domain-metric values. `dataforseo` and `serpapi` mean
 * the value was measured by a real data provider; `openai-estimate` means it is an AI
 * estimate.
 */
export type DataSource = 'dataforseo' | 'serpapi' | 'openai-estimate';

export type FindingRequires = 'none' | 'rendering' | 'external-service';

export type Device = 'Desktop' | 'Mobile';

export interface GeoLocation {
  code: string;
  name: string;
}

export interface LanguageOption {
  code: string;
  name: string;
}

/* ------------------------------------------------------------------ */
/* GET /api/providers                                                  */
/* ------------------------------------------------------------------ */

export interface ProviderStatus {
  configured: boolean;
  displayName: string;
  /** True when this provider returns estimates rather than measured data. */
  estimates: boolean;
  reason: string | null;
}

export interface ProviderEntry extends ProviderStatus {
  key: 'openai' | 'dataforseo' | 'serpapi' | 'pagespeed' | 'database';
}

export interface ProvidersResponse {
  openai: ProviderStatus;
  dataForSeo: ProviderStatus;
  serpApi: ProviderStatus;
  pageSpeed: ProviderStatus;
  database: ProviderStatus;
  /** Provider used for the next organic rank lookup, or null when none is configured. */
  activeProvider: 'dataforseo' | 'serpapi' | null;
  /** Provider used for backlink/domain metrics, or null when none is configured. */
  activeDomainProvider: 'openai' | 'dataforseo' | null;
  /** Flat, stable-keyed list of every provider for uniform rendering. */
  providers: ProviderEntry[];
}

/* ------------------------------------------------------------------ */
/* GET /api/health                                                     */
/* ------------------------------------------------------------------ */

export interface HealthResponse {
  status: 'UP' | 'DOWN' | string;
  database: 'UP' | 'DOWN' | string;
  timestamp: string;
}


/* ------------------------------------------------------------------ */
/* GET /api/overview                                                   */
/* ------------------------------------------------------------------ */

export interface ScoreDistributionBucket {
  range: string;
  count: number;
}

export interface OverviewRecentAudit {
  id: string;
  url: string;
  seoScore: number;
  criticalCount: number;
  warningCount: number;
  checkedAt: string;
}

export interface KeywordSummary {
  tracked: number;
  improved: number;
  declined: number;
  unchanged: number;
  notFound: number;
}

export interface RankTrendPoint {
  checkedAt: string;
  keyword: string;
  position: number | null;
  found: boolean;
}

export interface DomainSummary {
  configured: boolean;
  provider: string;
  source: DataSource;
  domain: string | null;
  metricName: string;
  domainRank: number | null;
  referringDomains: number | null;
  backlinks: number | null;
  lastUpdated: string | null;
}

export interface RecentActivity {
  type: string;
  message: string;
  at: string;
  href: string | null;
}

export interface OverviewResponse {
  totalAudits: number;
  averageSeoScore: number | null;
  lastAuditAt: string | null;
  scoreDistribution: ScoreDistributionBucket[];
  recentAudits: OverviewRecentAudit[];
  keywordSummary: KeywordSummary;
  rankTrend: RankTrendPoint[];
  domainSummary: DomainSummary;
  recentActivity: RecentActivity[];
}

/* ------------------------------------------------------------------ */
/* Audits                                                              */
/* ------------------------------------------------------------------ */

export interface AuditListItem {
  id: string;
  url: string;
  seoScore: number;
  criticalCount: number;
  warningCount: number;
  checkedAt: string;
}

export interface AuditListResponse {
  items: AuditListItem[];
  page: number;
  size: number;
  total: number;
}

export interface AuditRedirect {
  from: string;
  to: string;
  status: number;
}

export interface AuditSummary {
  critical: number;
  warning: number;
  passed: number;
  info: number;
  total: number;
  /** Semrush-style tiers added by the expanded audit engine. */
  errors?: number;
  warnings?: number;
  notices?: number;
  unavailable?: number;
}

export interface AuditCategory {
  key: string;
  label: string;
  score: number;
  weight: number;
  maxScore: number;
}

export interface AuditFinding {
  id: string;
  category: string;
  label: string;
  severity: FindingSeverity;
  /** Missing on audits stored before the expanded engine was deployed. */
  priority?: FindingPriority;
  message: string;
  recommendation: string | null;
  actual: string | null;
  expected: string | null;
  source: FindingSource;
  requires: FindingRequires;
  /** Why the issue matters, shown in the detail drawer. */
  why?: string | null;
  /** Exact URLs, selectors or snippets affected by the issue. */
  affected?: string[] | null;
}

export interface AuditTechnical {
  pageSizeBytes: number;
  htmlLength: number;
  elapsedMs: number;
  images: {
    total: number;
    withAlt: number;
  };
  links: {
    internal: number;
    external: number;
    broken: number;
    /** Missing on audits stored before detailed broken-link capture was added. */
    brokenItems?: AuditBrokenLink[] | null;
  };
}

export interface AuditBrokenLink {
  url: string;
  status: number | null;
  reason: string | null;
}

/** robots.txt permission for one AI crawler; never a citation/ranking claim. */
export interface AiCrawlerAccess {
  key: string;
  bot: string;
  engine: string;
  surface: string;
  status: 'allowed' | 'blocked' | 'unavailable';
  explicit: boolean;
  rule: string | null;
  note: string;
}

export interface AnalysisScope {
  staticHtml: boolean;
  browserRendering: boolean;
  pageSpeedInsights: boolean;
  limitations: string[];
}

export interface AuditReport {
  id: string;
  url: string;
  finalUrl: string;
  httpStatus: number;
  redirects: AuditRedirect[];
  checkedAt: string;
  seoScore: number;
  summary: AuditSummary;
  categories: AuditCategory[];
  findings: AuditFinding[];
  technical: AuditTechnical;
  /** Missing on audits stored before the AI crawler matrix was added. */
  aiCrawlers?: AiCrawlerAccess[] | null;
  analysisScope: AnalysisScope;
  /** Missing on audits stored before REA analytics were added. */
  rea?: ReaAnalytics | null;
}

/* ------------------------------------------------------------------ */
/* REA analytics                                                       */
/* ------------------------------------------------------------------ */

export interface ReaValuationDriver {
  key: string;
  label: string;
  value: string;
  detail: string;
}

export interface ReaValuation {
  domain: string | null;
  currency: string;
  low: number;
  mid: number;
  high: number;
  confidence: 'low' | 'medium' | 'high';
  confidenceScore: number;
  drivers: ReaValuationDriver[];
  methodology: string;
  asOf: string;
  limitations: string[];
}

export interface ReaLocationIndex {
  key: string;
  label: string;
  score: number;
  weight: number;
  evidence: string;
}

export interface ReaLocationGrade {
  score: number;
  grade: string;
  label: string;
  indices: ReaLocationIndex[];
  signals: string[];
  limitations: string[];
}

export type ReaStatus = 'available' | 'unavailable';

export interface ReaAnalytics {
  generatedAt: string;
  domain: string | null;
  valuation: ReaValuation | null;
  valuationStatus: ReaStatus;
  valuationReason: string | null;
  location: ReaLocationGrade | null;
  locationStatus: ReaStatus;
  locationReason: string | null;
  limitations: string[];
}

/* ------------------------------------------------------------------ */
/* POST /api/domain-rating                                             */
/* ------------------------------------------------------------------ */

export interface DomainMetrics {
  domainRank: number | null;
  referringDomains: number | null;
  backlinks: number | null;
  referringPages: number | null;
}

export interface DomainHistoryPoint {
  recordedAt: string;
  domainRank: number | null;
  referringDomains: number | null;
  backlinks: number | null;
  source: DataSource;
}

export interface DomainRatingResponse {
  domain: string;
  provider: string;
  providerKey: string;
  source: DataSource;
  metricName: string;
  metrics: DomainMetrics;
  history: DomainHistoryPoint[];
  fetchedAt: string;
  freshness: Freshness;
  notes: string[];
  /** Missing on domain responses created before REA analytics were added. */
  rea?: ReaAnalytics | null;
}

/* ------------------------------------------------------------------ */
/* POST /api/security/scan                                             */
/* ------------------------------------------------------------------ */

export interface SecurityScanRequest {
  url: string;
}

export type SecuritySeverity = 'critical' | 'high' | 'medium' | 'low' | 'info';
export type SecurityHeaderStatus = 'present' | 'missing' | 'weak' | 'not-applicable';

export interface SecurityHeaderCheck {
  key: string;
  label: string;
  status: SecurityHeaderStatus;
  value: string | null;
  expected: string;
  severity: SecuritySeverity;
  owasp: string;
  why: string;
  recommendation: string;
  snippet: string;
}

export interface SecurityFinding {
  ruleId: string;
  title: string;
  severity: SecuritySeverity;
  owasp: string;
  category: string;
  evidence: string;
  recommendation: string;
  snippet: string;
}

export interface SecurityScanResponse {
  requestedUrl: string;
  finalUrl: string;
  checkedAt: string;
  score: number;
  grade: string;
  summary: {
    critical: number;
    high: number;
    medium: number;
    low: number;
    passed: number;
    total: number;
  };
  engine: {
    name: string;
    mode: string;
    rulesEvaluated: number;
    description: string;
  };
  headers: SecurityHeaderCheck[];
  findings: SecurityFinding[];
  limitations: string[];
}

/* ------------------------------------------------------------------ */
/* Keywords                                                            */
/* ------------------------------------------------------------------ */

export interface RankResult {
  url: string;
  title: string | null;
  snippet: string | null;
}

export interface RankHistoryPoint {
  checkedAt: string;
  position: number | null;
  found: boolean;
  source: DataSource;
}

/** Stable SERP surface key plus the human-readable label supplied by the backend. */
export interface SerpFeature {
  key: string;
  label: string;
}

export interface KeywordRankResponse {
  keywordKey: string;
  keyword: string;
  targetDomain: string;
  location: GeoLocation;
  language: LanguageOption;
  device: Device;
  checkedAt: string;
  found: boolean;
  position: number | null;
  positionLabel: string;
  previousPosition: number | null;
  change: number | null;
  depthChecked: number;
  result: RankResult | null;
  serpFeatures: SerpFeature[];
  provider: string;
  source: DataSource;
  fallbackUsed: boolean;
  freshness: Freshness;
  history: RankHistoryPoint[];
}

export interface TrackedKeywordItem {
  keywordKey: string;
  keyword: string;
  targetDomain: string;
  location: GeoLocation;
  language: LanguageOption;
  device: Device;
  lastCheckedAt: string | null;
  lastPosition: number | null;
  previousPosition: number | null;
  change: number | null;
  found: boolean;
  provider: string | null;
  source: DataSource | null;
  depthChecked: number;
  serpFeatures: SerpFeature[];
}

export interface KeywordsListResponse {
  items: TrackedKeywordItem[];
}

export interface KeywordHistoryEntry {
  checkedAt: string;
  position: number | null;
  found: boolean;
  provider: string;
  source: DataSource;
  depthChecked: number;
  serpFeatures: SerpFeature[];
}

export interface KeywordCheckJobResponse {
  jobId: string;
  status: 'QUEUED' | 'RUNNING' | 'SUCCEEDED' | 'FAILED';
  keywordKey: string;
  createdAt: string;
  startedAt: string | null;
  completedAt: string | null;
  result: KeywordRankResponse | null;
  error: {
    code: string;
    message: string;
    details: Record<string, unknown> | null;
  } | null;
}

export interface SerpOverviewFeatureCount {
  key: string;
  label: string;
  count: number;
}

export interface SerpOverviewItem {
  keywordKey: string;
  keyword: string;
  targetDomain: string;
  location: GeoLocation;
  language: LanguageOption;
  device: Device;
  checkedAt: string | null;
  found: boolean;
  position: number | null;
  previousPosition: number | null;
  change: number | null;
  provider: string | null;
  source: DataSource | null;
  serpFeatures: SerpFeature[];
}

export interface SerpOverviewResponse {
  generatedAt: string;
  trackedKeywords: number;
  found: number;
  notFound: number;
  unchecked: number;
  improved: number;
  declined: number;
  unchanged: number;
  averagePosition: number | null;
  featureBreakdown: SerpOverviewFeatureCount[];
  items: SerpOverviewItem[];
}

export interface KeywordHistoryResponse {
  keywordKey: string;
  keyword: string;
  targetDomain: string;
  location: GeoLocation;
  language: LanguageOption;
  device: Device;
  entries: KeywordHistoryEntry[];
}

/* ------------------------------------------------------------------ */
/* Requests                                                            */
/* ------------------------------------------------------------------ */

export interface CreateAuditRequest {
  url: string;
}

export interface DomainRatingRequest {
  domain: string;
}

export interface KeywordRankRequest {
  keyword: string;
  domain: string;
  location: string;
  language: string;
  device: Device;
}

/* ------------------------------------------------------------------ */
/* POST /api/ai-visibility                                             */
/* ------------------------------------------------------------------ */

export interface AiVisibilityBrand {
  name: string;
  domain: string;
  source: string | null;
  mentions: {
    title: number;
    description: number;
    h1: number;
    headings: number;
    body: number;
  };
  signals: string[];
}

export interface AiVisibilitySignal {
  label: string;
  present: boolean;
  detail: string;
}

export interface AiVisibilityCitation {
  engine: string;
  status: string;
  answerUrl: string | null;
  citedUrl: string | null;
  reason: string | null;
}

export interface AiVisibilityPrompt {
  id: string;
  prompt: string;
  intent: string;
  sourceSignals: string[];
  citations: AiVisibilityCitation[];
}

export interface AiVisibilityEngineStatus {
  key: string;
  label: string;
  status: string;
  reason: string;
}

export interface AiVisibilityResponse {
  requestedUrl: string;
  finalUrl: string;
  checkedAt: string;
  brand: AiVisibilityBrand;
  readinessScore: number;
  readinessSignals: AiVisibilitySignal[];
  crawlers: AiCrawlerAccess[];
  prompts: AiVisibilityPrompt[];
  measurement: {
    status: string;
    summary: string;
    engines: AiVisibilityEngineStatus[];
  };
  limitations: string[];
}

export interface AiVisibilityRequest {
  url: string;
}

/* ------------------------------------------------------------------ */
/* POST /api/competitors/benchmark                                     */
/* ------------------------------------------------------------------ */

export interface CompetitorIssueCounts {
  errors: number;
  warnings: number;
  notices: number;
  unavailable: number;
}

export interface CompetitorCoreWebVitals {
  lcp: string | null;
  cls: string | null;
  inp: string | null;
  status: FindingPriority | 'unavailable';
  measured: boolean;
}

export interface CompetitorCrawlerSummary {
  allowed: number;
  blocked: number;
  unknown: number;
  total: number;
}

export interface CompetitorFailure {
  code: string;
  message: string;
}

export interface CompetitorResult {
  role: 'primary' | 'competitor';
  requestedUrl: string;
  finalUrl: string | null;
  domain: string;
  auditId: string | null;
  checkedAt: string | null;
  measured: boolean;
  seoScore: number | null;
  issues: CompetitorIssueCounts | null;
  coreWebVitals: CompetitorCoreWebVitals;
  aiCrawlers: AiCrawlerAccess[];
  aiCrawlerSummary: CompetitorCrawlerSummary;
  error: CompetitorFailure | null;
}

export interface CompetitorBenchmarkResponse {
  checkedAt: string;
  results: CompetitorResult[];
  limitations: string[];
}

export interface CompetitorBenchmarkRequest {
  primaryUrl: string;
  competitorUrls: string[];
}

/* ------------------------------------------------------------------ */
/* GET /api/mcp/manifest                                               */
/* ------------------------------------------------------------------ */

export interface McpToolParameter {
  name: string;
  location: string;
  required: boolean;
  description: string;
}

export interface McpTool {
  name: string;
  description: string;
  method: string;
  endpoint: string;
  parameters: McpToolParameter[];
  returns: string;
}

export interface McpManifestResponse {
  name: string;
  version: string;
  description: string;
  transport: string;
  tools: McpTool[];
  limitations: string[];
}
