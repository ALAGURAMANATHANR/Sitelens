import { useState, type FormEvent, type ReactNode } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertTriangle,
  ArrowUpRight,
  CheckCircle2,
  Gauge,
  Plus,
  Search,
  ShieldCheck,
  Users,
  XCircle,
  type LucideIcon,
} from 'lucide-react';
import { api } from '../../services/api/endpoints';
import { ApiError, toApiError } from '../../services/api/errors';
import { AuthGatekeeperMeter, useAuthGatekeeper } from '../../components/gate/AuthGatekeeper';
import { validateAuditUrl } from '../../utils/validation';
import { PageHeader } from '../../components/layout/PageHeader';
import { CrawlerStatusBadge } from '../../components/ai/AiCrawlerMatrix';
import { Badge } from '../../components/ui/badge';
import { Button, buttonVariants } from '../../components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '../../components/ui/card';
import { ErrorState } from '../../components/ui/error-state';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { Skeleton } from '../../components/ui/skeleton';
import { formatDateTime, formatNumber } from '../../utils/format';
import type { CompetitorBenchmarkResponse, CompetitorResult } from '../../types/api';

const MAX_COMPETITORS = 3;

type ResultState =
  | { status: 'idle' }
  | { status: 'loading' }
  | { status: 'success'; data: CompetitorBenchmarkResponse }
  | { status: 'error'; error: ApiError };

interface FieldErrors {
  primary?: string;
  competitors: Array<string | null>;
}

const EMPTY_ERRORS: FieldErrors = { competitors: [null, null, null] };

export function CompetitorsPage(): JSX.Element {
  const { gate } = useAuthGatekeeper();
  const [primary, setPrimary] = useState('');
  const [competitors, setCompetitors] = useState<string[]>(['', '', '']);
  const [errors, setErrors] = useState<FieldErrors>(EMPTY_ERRORS);
  const [result, setResult] = useState<ResultState>({ status: 'idle' });

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const nextErrors = validate(primary, competitors);
    setErrors(nextErrors);
    if (nextErrors.primary || nextErrors.competitors.some(Boolean)) return;
    const targets = competitors.map((value) => value.trim()).filter(Boolean);
    await runBenchmark(primary.trim(), targets);
  };

  const runBenchmark = async (primaryUrl: string, competitorUrls: string[]) => {
    const allowed = await gate(async () => {
      setResult({ status: 'loading' });
      try {
        const data = await api.benchmarkCompetitors({ primaryUrl, competitorUrls });
        setResult({ status: 'success', data });
      } catch (error) {
        setResult({ status: 'error', error: toApiError(error) });
      }
    });
    if (!allowed) setResult({ status: 'idle' });
  };

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Competitors"
        title="Side-by-side site benchmark"
        description="Audit one primary URL and up to three competitors in parallel. Compare Site Health, Core Web Vitals, on-page errors and AI crawler accessibility from the same measured evidence."
        actions={
          <Badge variant="outline" className="h-8 px-3">
            <Users className="h-3.5 w-3.5" aria-hidden="true" />
            Up to 4 sites
          </Badge>
        }
      />

      <Card>
        <CardHeader>
          <CardTitle>Choose the sites to compare</CardTitle>
          <p className="text-sm text-muted">
            Each site receives a fresh audit. Results are independent: a blocked or slow competitor
            does not hide the other columns.
          </p>
        </CardHeader>
        <CardContent>
          <form onSubmit={submit} noValidate className="space-y-5">
            <div>
              <Label htmlFor="primary-url">Primary site</Label>
              <div className="relative">
                <Search
                  aria-hidden="true"
                  className="pointer-events-none absolute left-2.5 top-1/2 h-4 w-4 -translate-y-1/2 text-primary"
                />
                <Input
                  id="primary-url"
                  name="primaryUrl"
                  placeholder="https://your-site.com/page"
                  className="pl-8"
                  value={primary}
                  invalid={errors.primary !== undefined}
                  aria-describedby={errors.primary ? 'primary-url-error' : undefined}
                  onChange={(event) => {
                    setPrimary(event.target.value);
                    if (errors.primary) setErrors((current) => ({ ...current, primary: undefined }));
                  }}
                />
              </div>
              {errors.primary && (
                <p id="primary-url-error" role="alert" className="mt-1.5 text-sm text-danger">
                  {errors.primary}
                </p>
              )}
            </div>

            <div className="grid gap-3 md:grid-cols-3">
              {competitors.map((value, index) => (
                <div key={index}>
                  <Label htmlFor={`competitor-${index}`}>Competitor {index + 1}</Label>
                  <Input
                    id={`competitor-${index}`}
                    name={`competitor-${index}`}
                    placeholder={`https://competitor-${index + 1}.com/page`}
                    value={value}
                    invalid={Boolean(errors.competitors[index])}
                    aria-describedby={errors.competitors[index] ? `competitor-${index}-error` : undefined}
                    onChange={(event) => {
                      const next = [...competitors];
                      next[index] = event.target.value;
                      setCompetitors(next);
                      if (errors.competitors[index]) {
                        setErrors((current) => {
                          const nextErrors = [...current.competitors];
                          nextErrors[index] = null;
                          return { ...current, competitors: nextErrors };
                        });
                      }
                    }}
                  />
                  {errors.competitors[index] && (
                    <p id={`competitor-${index}-error`} role="alert" className="mt-1.5 text-sm text-danger">
                      {errors.competitors[index]}
                    </p>
                  )}
                </div>
              ))}
            </div>

            <div className="flex flex-wrap items-center justify-between gap-3">
              <p className="text-xs text-muted">
                {MAX_COMPETITORS} competitor slots maximum. Core Web Vitals require a configured PageSpeed
                Insights key.
              </p>
              <Button type="submit" variant="brand" loading={result.status === 'loading'}>
                {result.status === 'loading' ? (
                  'Auditing sites…'
                ) : (
                  <>
                    <Plus className="h-4 w-4" aria-hidden="true" />
                    Run comparison
                  </>
                )}
              </Button>
            </div>
            <AuthGatekeeperMeter />
          </form>
        </CardContent>
      </Card>

      {result.status === 'idle' && (
        <Card className="border-dashed bg-card/70">
          <CardContent className="flex gap-4">
            <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-primary-bg text-primary">
              <ShieldCheck className="h-5 w-5" aria-hidden="true" />
            </span>
            <div className="space-y-1">
              <p className="font-semibold text-foreground">What the matrix compares</p>
              <p className="text-sm text-muted">
                Site Health score, error/warning counts, LCP, CLS, INP, and robots.txt permission for
                GPTBot, ClaudeBot, Google-Extended, PerplexityBot and Perplexity-User. No metric is
                estimated when the underlying provider is unavailable.
              </p>
            </div>
          </CardContent>
        </Card>
      )}

      {result.status === 'loading' && (
        <div className="space-y-6">
          <Skeleton className="h-80 w-full rounded-2xl" />
          <Skeleton className="h-64 w-full rounded-2xl" />
        </div>
      )}

      {result.status === 'error' && (
        <ErrorState
          error={result.error}
          onRetry={() => {
            const targets = competitors.map((value) => value.trim()).filter(Boolean);
            void runBenchmark(primary.trim(), targets);
          }}
        />
      )}

      {result.status === 'success' && <BenchmarkResult data={result.data} />}
    </div>
  );
}

function validate(primary: string, competitors: string[]): FieldErrors {
  const next: FieldErrors = { competitors: competitors.map(() => null) };
  next.primary = validateAuditUrl(primary) ?? undefined;
  const seen = new Set<string>();
  if (!next.primary) {
    seen.add(primary.trim().replace(/\/+$/, '').toLowerCase());
  }
  let filled = 0;
  competitors.forEach((value, index) => {
    if (value.trim().length === 0) return;
    filled++;
    const message = validateAuditUrl(value);
    if (message) {
      next.competitors[index] = message;
      return;
    }
    const normalized = value.trim().replace(/\/+$/, '').toLowerCase();
    if (seen.has(normalized)) {
      next.competitors[index] = 'Use a unique URL for each site.';
      return;
    }
    seen.add(normalized);
  });
  if (filled === 0 && !next.primary) {
    next.competitors[0] = 'Add at least one competitor URL.';
  }
  return next;
}

function BenchmarkResult({ data }: { data: CompetitorBenchmarkResponse }): JSX.Element {
  const bots = uniqueBots(data.results);
  return (
    <div className="space-y-6">
      <Card>
        <CardHeader className="flex-row items-start justify-between gap-4 space-y-0">
          <div>
            <CardTitle>Comparison matrix</CardTitle>
            <p className="text-sm text-muted">
              {data.results.length} sites audited · {formatDateTime(data.checkedAt)}
            </p>
          </div>
          <Badge variant="success">Fresh audits</Badge>
        </CardHeader>
        <CardContent className="p-0">
          <div className="overflow-x-auto">
            <table className="w-full min-w-[760px] border-collapse text-sm">
              <thead>
                <tr className="border-b border-border bg-surface/60 text-left">
                  <th className="sticky left-0 z-10 bg-surface px-4 py-3 text-xs font-semibold uppercase tracking-wide text-muted">
                    Metric
                  </th>
                  {data.results.map((site) => (
                    <th key={`${site.role}-${site.requestedUrl}`} className="min-w-[11rem] px-4 py-3">
                      <div className="flex items-center gap-2">
                        <span className="font-semibold text-foreground">{site.domain || 'Unknown site'}</span>
                        <Badge variant={site.role === 'primary' ? 'primary' : 'outline'}>
                          {site.role === 'primary' ? 'Primary' : 'Competitor'}
                        </Badge>
                      </div>
                      <p className="mt-1 truncate text-xs font-normal text-muted" title={site.finalUrl ?? site.requestedUrl}>
                        {site.finalUrl ?? site.requestedUrl}
                      </p>
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {data.results.some((site) => site.error) && (
                  <MatrixRow label="Status" icon={AlertTriangle}>
                    {data.results.map((site) => (
                      <td key={`status-${site.requestedUrl}`} className="px-4 py-3 align-top">
                        {site.error ? (
                          <div className="space-y-1">
                            <Badge variant="danger">{site.error.code}</Badge>
                            <p className="text-xs leading-relaxed text-muted">{site.error.message}</p>
                          </div>
                        ) : (
                          <Badge variant="success">
                            <CheckCircle2 className="h-3 w-3" aria-hidden="true" />
                            Audited
                          </Badge>
                        )}
                      </td>
                    ))}
                  </MatrixRow>
                )}

                <MatrixRow label="Site Health" icon={Gauge}>
                  {data.results.map((site) => (
                    <td key={`score-${site.requestedUrl}`} className="px-4 py-3 align-top">
                      <ScoreCell site={site} />
                    </td>
                  ))}
                </MatrixRow>

                <MatrixRow label="On-page issues" icon={AlertTriangle}>
                  {data.results.map((site) => (
                    <td key={`issues-${site.requestedUrl}`} className="px-4 py-3 align-top">
                      {site.issues ? (
                        <div className="flex flex-wrap gap-1.5">
                          <Badge variant={site.issues.errors > 0 ? 'danger' : 'success'}>
                            {formatNumber(site.issues.errors)} errors
                          </Badge>
                          <Badge variant={site.issues.warnings > 0 ? 'warning' : 'neutral'}>
                            {formatNumber(site.issues.warnings)} warnings
                          </Badge>
                          <Badge variant="neutral">{formatNumber(site.issues.notices)} notices</Badge>
                        </div>
                      ) : (
                        <span className="text-muted">—</span>
                      )}
                    </td>
                  ))}
                </MatrixRow>

                <MatrixRow label="Core Web Vitals" icon={Gauge}>
                  {data.results.map((site) => (
                    <td key={`cwv-${site.requestedUrl}`} className="px-4 py-3 align-top">
                      <CwvCell site={site} />
                    </td>
                  ))}
                </MatrixRow>

                <MatrixRow label="AI crawler access" icon={ShieldCheck}>
                  {data.results.map((site) => (
                    <td key={`crawlers-${site.requestedUrl}`} className="px-4 py-3 align-top">
                      <div className="flex flex-wrap gap-1.5">
                        <Badge variant="success">{site.aiCrawlerSummary.allowed} allowed</Badge>
                        <Badge variant={site.aiCrawlerSummary.blocked > 0 ? 'danger' : 'neutral'}>
                          {site.aiCrawlerSummary.blocked} blocked
                        </Badge>
                        {site.aiCrawlerSummary.unknown > 0 && (
                          <Badge variant="warning">{site.aiCrawlerSummary.unknown} unknown</Badge>
                        )}
                      </div>
                    </td>
                  ))}
                </MatrixRow>

                <tr className="border-t border-border">
                  <td className="sticky left-0 z-10 bg-card px-4 py-3" />
                  {data.results.map((site) => (
                    <td key={`link-${site.requestedUrl}`} className="px-4 py-3 align-top">
                      {site.auditId ? (
                        <Link
                          to={`/audits/${site.auditId}`}
                          className={buttonVariants({ variant: 'secondary', size: 'sm' })}
                        >
                          Open report
                          <ArrowUpRight className="h-3.5 w-3.5" aria-hidden="true" />
                        </Link>
                      ) : (
                        <span className="text-xs text-muted">No report</span>
                      )}
                    </td>
                  ))}
                </tr>
              </tbody>
            </table>
          </div>
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>AI crawler matrix</CardTitle>
          <p className="text-sm text-muted">
            Each cell reads robots.txt permission for that site&apos;s audited path. Blocked is a clear
            crawl restriction; unknown means robots.txt could not be verified.
          </p>
        </CardHeader>
        <CardContent className="p-0">
          <div className="overflow-x-auto">
            <table className="w-full min-w-[760px] border-collapse text-sm">
              <thead>
                <tr className="border-b border-border bg-surface/60 text-left">
                  <th className="sticky left-0 z-10 bg-surface px-4 py-3 text-xs font-semibold uppercase tracking-wide text-muted">
                    Crawler
                  </th>
                  {data.results.map((site) => (
                    <th key={`bot-head-${site.requestedUrl}`} className="px-4 py-3 text-xs font-semibold text-foreground">
                      {site.domain || site.requestedUrl}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {bots.map((bot) => (
                  <tr key={bot} className="border-b border-border/70 last:border-0">
                    <td className="sticky left-0 z-10 bg-card px-4 py-3 font-mono text-xs font-semibold text-foreground">
                      {bot}
                    </td>
                    {data.results.map((site) => {
                      const crawler = site.aiCrawlers.find((entry) => entry.bot === bot);
                      return (
                        <td key={`${bot}-${site.requestedUrl}`} className="px-4 py-3 align-top">
                          {crawler ? <CrawlerStatusBadge status={crawler.status} /> : <span className="text-muted">—</span>}
                        </td>
                      );
                    })}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle className="flex items-center gap-2">
            <AlertTriangle className="h-4 w-4 text-muted" aria-hidden="true" />
            Scope and limitations
          </CardTitle>
        </CardHeader>
        <CardContent>
          <ul className="space-y-2 text-sm text-muted">
            {data.limitations.map((limitation) => (
              <li key={limitation} className="flex gap-2">
                <span aria-hidden="true" className="mt-2 h-1.5 w-1.5 shrink-0 rounded-full bg-warning" />
                {limitation}
              </li>
            ))}
          </ul>
        </CardContent>
      </Card>
    </div>
  );
}

function MatrixRow({
  label,
  icon: Icon,
  children,
}: {
  label: string;
  icon: LucideIcon;
  children: ReactNode;
}): JSX.Element {
  return (
    <tr className="border-b border-border/70 last:border-0">
      <th className="sticky left-0 z-10 bg-card px-4 py-3 text-left align-top">
        <span className="flex items-center gap-2 text-xs font-semibold text-foreground">
          <Icon className="h-3.5 w-3.5 text-muted" aria-hidden="true" />
          {label}
        </span>
      </th>
      {children}
    </tr>
  );
}

function ScoreCell({ site }: { site: CompetitorResult }): JSX.Element {
  if (!site.measured || site.seoScore === null) {
    return <span className="text-muted">—</span>;
  }
  const tone = site.seoScore >= 90 ? 'success' : site.seoScore >= 70 ? 'primary' : site.seoScore >= 50 ? 'warning' : 'danger';
  return (
    <div className="flex items-center gap-2">
      <span className="text-2xl font-bold tabular-nums text-foreground">{site.seoScore}</span>
      <Badge variant={tone}>{site.seoScore >= 90 ? 'Excellent' : site.seoScore >= 70 ? 'Healthy' : site.seoScore >= 50 ? 'Needs work' : 'Critical'}</Badge>
    </div>
  );
}

function CwvCell({ site }: { site: CompetitorResult }): JSX.Element {
  const cwv = site.coreWebVitals;
  if (!cwv.measured) {
    return (
      <div className="flex items-start gap-1.5 text-xs text-muted">
        <XCircle className="mt-0.5 h-3.5 w-3.5 shrink-0" aria-hidden="true" />
        Not measured
      </div>
    );
  }
  return (
    <div className="space-y-1 text-xs text-muted">
      <div className="flex flex-wrap gap-x-3 gap-y-1">
        <span>LCP {cwv.lcp ?? '—'}</span>
        <span>CLS {cwv.cls ?? '—'}</span>
        <span>INP {cwv.inp ?? '—'}</span>
      </div>
      <Badge variant={cwv.status === 'passed' ? 'success' : cwv.status === 'warning' ? 'warning' : 'neutral'}>
        {cwv.status === 'passed' ? 'Good' : cwv.status === 'warning' ? 'Needs improvement' : cwv.status}
      </Badge>
    </div>
  );
}

function uniqueBots(results: CompetitorResult[]): string[] {
  const bots = new Set<string>();
  results.forEach((site) => site.aiCrawlers.forEach((crawler) => bots.add(crawler.bot)));
  return bots.size > 0
    ? [...bots]
    : ['GPTBot', 'ClaudeBot', 'Google-Extended', 'PerplexityBot', 'Perplexity-User'];
}
