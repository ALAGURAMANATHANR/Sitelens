import { Link } from 'react-router-dom';
import {
  AlertTriangle,
  ArrowRight,
  CheckCircle2,
  Clock3,
  Code2,
  FileText,
  Gauge,
  Globe2,
  Image as ImageIcon,
  Info,
  Link2,
  Plus,
  ScanLine,
  ShieldCheck,
  TrendingUp,
  XCircle,
} from 'lucide-react';
import { api } from '../../services/api/endpoints';
import { useAsync } from '../../state/useAsync';
import { usePageRefresh, useShell } from '../../components/layout/AppShell';
import { PageHeader } from '../../components/layout/PageHeader';
import { MetricTile } from '../../components/common/MetricTile';
import { ScoreRing } from '../../components/common/ScoreRing';
import { PriorityBadge, countByPriority, priorityOf } from '../../components/common/SeverityBadge';
import { Badge } from '../../components/ui/badge';
import { buttonVariants } from '../../components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '../../components/ui/card';
import { EmptyState } from '../../components/ui/empty-state';
import { ErrorState } from '../../components/ui/error-state';
import { Progress, toneForScore } from '../../components/ui/progress';
import { Skeleton } from '../../components/ui/skeleton';
import type { AuditReport, FindingPriority } from '../../types/api';
import { displayUrl, formatBytes, formatDateTime, formatMs, formatNumber, formatRelativeTime } from '../../utils/format';
import { cn } from '../../utils/utils';
import { DomainMetricsCard } from './DomainMetricsCard';
import { ProjectOverview } from './ProjectOverview';
import { RankTrendWidget } from './RankTrendWidget';
import { RecentAuditsTable } from './RecentAuditsTable';
import { TeamWorkspaceHub } from './TeamWorkspaceHub';

const HEALTH_COPY: Record<ReturnType<typeof toneForScore>, string> = {
  success: 'Excellent',
  primary: 'Healthy',
  warning: 'Needs attention',
  danger: 'Critical',
};

const HEALTH_TONE: Record<ReturnType<typeof toneForScore>, string> = {
  success: 'bg-success-bg text-success',
  primary: 'bg-primary-bg text-primary',
  warning: 'bg-warning-bg text-warning',
  danger: 'bg-danger-bg text-danger',
};

const PRIORITY_CARDS: Array<{
  id: FindingPriority;
  label: string;
  icon: typeof XCircle;
  tone: string;
  bg: string;
}> = [
  { id: 'error', label: 'Errors', icon: XCircle, tone: 'text-danger', bg: 'bg-danger-bg' },
  { id: 'warning', label: 'Warnings', icon: AlertTriangle, tone: 'text-warning', bg: 'bg-warning-bg' },
  { id: 'notice', label: 'Notices', icon: Info, tone: 'text-info', bg: 'bg-info-bg' },
];

function latestCounts(latest: AuditReport | null): Map<FindingPriority, number> {
  if (!latest) return new Map();
  return new Map(countByPriority(latest.findings).map((entry) => [entry.priority, entry.count]));
}

export function DashboardPage(): JSX.Element {
  const { auditQuery } = useShell();
  const overview = useAsync((signal) => api.overview(signal), []);
  const latestId = overview.data?.recentAudits[0]?.id ?? null;
  const latest = useAsync(
    (signal) => (latestId ? api.getAudit(latestId, signal) : Promise.resolve(null)),
    [latestId],
  );
  usePageRefresh(() => {
    overview.refresh();
    latest.refresh();
  });

  const isLoading = overview.status === 'loading' && overview.data === null;
  const latestLoading = latestId !== null && latest.status === 'loading' && latest.data === null;
  const data = overview.data;
  const latestAudit = latest.data;
  const counts = latestCounts(latestAudit);
  const healthScore = latestAudit?.seoScore ?? data?.averageSeoScore ?? null;
  const healthTone = healthScore === null ? 'primary' : toneForScore(healthScore);
  const categoryRows = latestAudit?.categories ?? [];
  const topFindings =
    latestAudit?.findings
      .filter((finding) => ['error', 'warning'].includes(priorityOf(finding)))
      .slice(0, 4) ?? [];

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Workspace"
        title="Site health dashboard"
        description="A live view of your latest crawl, issue severity, core technical signals and ranking momentum."
        actions={
          <>
            <Link to="/audits" className={buttonVariants({ variant: 'secondary', size: 'sm' })}>
              View all audits
            </Link>
            <Link to="/audits/new" className={buttonVariants({ variant: 'brand', size: 'sm' })}>
              <Plus aria-hidden="true" className="h-4 w-4" />
              New audit
            </Link>
          </>
        }
      />

      <ProjectOverview onCreated={() => { overview.refresh(); latest.refresh(); }} />

      {overview.error && data === null ? (
        <ErrorState error={overview.error} onRetry={overview.refresh} />
      ) : data && data.totalAudits === 0 ? (
        <Card className="overflow-hidden">
          <CardContent className="relative px-6 py-10 sm:px-10">
            <div className="pointer-events-none absolute -right-16 -top-24 h-64 w-64 rounded-full bg-brand-gradient opacity-10 blur-3xl" aria-hidden="true" />
            <div className="relative max-w-2xl">
              <span className="inline-flex items-center gap-2 rounded-full bg-primary-bg px-3 py-1 text-xs font-semibold text-primary">
                <ScanLine aria-hidden="true" className="h-3.5 w-3.5" />
                Your first crawl is free
              </span>
              <h2 className="mt-4 text-balance text-2xl font-bold tracking-tight text-foreground sm:text-3xl">
                Find the issues that are holding your site back.
              </h2>
              <p className="mt-3 text-sm leading-relaxed text-muted">
                Enter any public URL. SiteLens fetches the page, analyses metadata, content, links, images and
                technical signals, then scores every check with a plain-English fix.
              </p>
              <div className="mt-6 flex flex-wrap gap-3">
                <Link to="/audits/new" className={buttonVariants({ variant: 'brand', size: 'lg' })}>
                  Run your first audit
                  <ArrowRight aria-hidden="true" className="h-4 w-4" />
                </Link>
                <Link to="/settings" className={buttonVariants({ variant: 'outline', size: 'lg' })}>
                  Check provider setup
                </Link>
              </div>
            </div>
          </CardContent>
        </Card>
      ) : (
        <>
          <TeamWorkspaceHub
            domain={data?.domainSummary ?? null}
            audit={latestAudit}
            recentAudits={data?.recentAudits ?? []}
          />

          <div className="grid gap-4 xl:grid-cols-[1.3fr_0.7fr]">
            <Card className="relative overflow-hidden">
              <div
                className="pointer-events-none absolute -right-20 -top-28 h-72 w-72 rounded-full bg-brand-gradient opacity-[0.12] blur-3xl"
                aria-hidden="true"
              />
              <CardContent className="relative flex flex-col gap-6 p-5 sm:p-6 lg:flex-row lg:items-center lg:justify-between">
                <div className="flex min-w-0 flex-col items-start gap-5 sm:flex-row sm:items-center">
                  {isLoading || latestLoading ? (
                    <Skeleton className="h-36 w-36 rounded-full" />
                  ) : (
                    <ScoreRing score={healthScore} size={150} strokeWidth={12} label="Site health" />
                  )}
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <p className="text-[0.65rem] font-bold uppercase tracking-[0.2em] text-muted">Site health</p>
                      {healthScore !== null && (
                        <span className={cn('rounded-full px-2.5 py-1 text-[0.65rem] font-bold uppercase tracking-wide', HEALTH_TONE[healthTone])}>
                          {HEALTH_COPY[healthTone]}
                        </span>
                      )}
                    </div>
                    <p className="mt-2 truncate text-xl font-bold tracking-tight text-foreground">
                      {latestAudit ? displayUrl(latestAudit.finalUrl || latestAudit.url) : 'No crawl yet'}
                    </p>
                    <p className="mt-1 text-sm text-muted">
                      {latestAudit
                        ? `Latest crawl ${formatRelativeTime(latestAudit.checkedAt)} · ${formatDateTime(latestAudit.checkedAt)}`
                        : 'Run an audit to calculate your site health score.'}
                    </p>
                    {latestAudit && (
                      <div className="mt-4 flex flex-wrap items-center gap-2">
                        <Link
                          to={`/audits/${latestAudit.id}`}
                          className={buttonVariants({ variant: 'brand', size: 'sm' })}
                        >
                          Open report
                          <ArrowRight aria-hidden="true" className="h-3.5 w-3.5" />
                        </Link>
                        <Link
                          to={`/audits/new?url=${encodeURIComponent(latestAudit.finalUrl || latestAudit.url)}&run=1`}
                          className={buttonVariants({ variant: 'outline', size: 'sm' })}
                        >
                          Re-run audit
                        </Link>
                      </div>
                    )}
                  </div>
                </div>

                <div className="grid w-full shrink-0 grid-cols-3 gap-2 lg:w-auto lg:grid-cols-1">
                  {PRIORITY_CARDS.map((card) => (
                    <div key={card.id} className="rounded-xl border border-border bg-surface p-3">
                      <div className="flex items-center gap-1.5">
                        <span className={cn('flex h-6 w-6 items-center justify-center rounded-md', card.bg)}>
                          <card.icon aria-hidden="true" className={cn('h-3.5 w-3.5', card.tone)} />
                        </span>
                        <span className="text-[0.62rem] font-bold uppercase tracking-wide text-muted">{card.label}</span>
                      </div>
                      <div className="mt-2 text-xl font-bold tabular-nums text-foreground">
                        {latestLoading ? <Skeleton className="h-6 w-8" /> : counts.get(card.id) ?? (latestAudit ? 0 : '-')}
                      </div>
                    </div>
                  ))}
                </div>
              </CardContent>
            </Card>

            <Card>
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <ShieldCheck aria-hidden="true" className="h-4 w-4 text-primary" />
                  Priority fixes
                </CardTitle>
              </CardHeader>
              <CardContent className="space-y-3">
                {latestLoading ? (
                  <div className="space-y-2">
                    <Skeleton className="h-12 w-full" />
                    <Skeleton className="h-12 w-full" />
                    <Skeleton className="h-12 w-full" />
                  </div>
                ) : topFindings.length === 0 ? (
                  <p className="py-4 text-sm text-muted">
                    {latestAudit ? 'No errors or warnings in the latest crawl. Nice work.' : 'Run an audit to see priority fixes here.'}
                  </p>
                ) : (
                  topFindings.map((finding) => (
                    <Link
                      key={finding.id}
                      to={`/audits/${latestAudit?.id}`}
                      className="flex items-start gap-3 rounded-lg border border-border bg-surface p-3 transition-colors hover:border-primary hover:bg-surface"
                    >
                      <PriorityBadge priority={priorityOf(finding)} className="mt-0.5 shrink-0" />
                      <span className="min-w-0">
                        <span className="block text-sm font-medium text-foreground">{finding.label}</span>
                        <span className="mt-0.5 block truncate text-xs text-muted">{finding.message}</span>
                      </span>
                    </Link>
                  ))
                )}
                {latestAudit && topFindings.length > 0 && (
                  <Link
                    to={`/audits/${latestAudit.id}`}
                    className="inline-flex items-center gap-1.5 pt-1 text-xs font-semibold text-primary hover:underline"
                  >
                    See all findings
                    <ArrowRight aria-hidden="true" className="h-3.5 w-3.5" />
                  </Link>
                )}
              </CardContent>
            </Card>
          </div>

          <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <MetricTile
              label="Audits run"
              value={data ? formatNumber(data.totalAudits) : null}
              icon={FileText}
              isLoading={isLoading}
              tone="primary"
              hint={data?.lastAuditAt ? `Last ${formatRelativeTime(data.lastAuditAt)}` : undefined}
            />
            <MetricTile
              label="Average health"
              value={data?.averageSeoScore === null || data?.averageSeoScore === undefined ? null : data.averageSeoScore.toFixed(1)}
              icon={Gauge}
              isLoading={isLoading}
              tone="success"
              hint="Across all audits"
            />
            <MetricTile
              label="Tracked keywords"
              value={data ? formatNumber(data.keywordSummary.tracked) : null}
              icon={TrendingUp}
              isLoading={isLoading}
              tone="primary"
              hint={data ? `${formatNumber(data.keywordSummary.improved)} improved · ${formatNumber(data.keywordSummary.declined)} declined` : undefined}
            />
            <MetricTile
              label="Referring domains"
              value={data?.domainSummary.referringDomains ?? null}
              icon={Link2}
              isLoading={isLoading}
              tone="success"
              hint={data?.domainSummary.domain ?? 'Connect a domain provider'}
            />
          </div>

          <div className="grid gap-4 xl:grid-cols-2">
            <Card>
              <CardHeader className="flex-row items-center justify-between gap-3">
                <div>
                  <CardTitle>Core metrics</CardTitle>
                  <p className="mt-0.5 text-xs text-muted">Category performance from the latest crawl.</p>
                </div>
                {latestAudit && (
                  <Badge variant="primary">{latestAudit.findings.length} checks</Badge>
                )}
              </CardHeader>
              <CardContent>
                {isLoading || latestLoading ? (
                  <div className="space-y-4">
                    {[0, 1, 2, 3].map((item) => (
                      <Skeleton key={item} className="h-10 w-full" />
                    ))}
                  </div>
                ) : categoryRows.length === 0 ? (
                  <EmptyState
                    title="No category breakdown yet"
                    description="Run an audit to see crawlability, metadata, links and markup scores."
                    className="py-6"
                  />
                ) : (
                  <ul className="space-y-4">
                    {categoryRows.map((category) => (
                      <li key={category.key} className="space-y-1.5">
                        <div className="flex items-baseline justify-between gap-3">
                          <span className="text-sm font-medium text-foreground">{category.label}</span>
                          <span className="text-sm tabular-nums text-muted">
                            <span className="font-semibold text-foreground">{category.score}</span>
                            <span className="text-xs"> / {category.maxScore}</span>
                          </span>
                        </div>
                        <Progress value={category.score} tone={toneForScore(category.score)} label={`${category.label} score`} />
                      </li>
                    ))}
                  </ul>
                )}
              </CardContent>
            </Card>

            <Card>
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <ScanLine aria-hidden="true" className="h-4 w-4 text-primary" />
                  Crawl snapshot
                </CardTitle>
                <p className="text-xs text-muted">What the latest audit actually inspected.</p>
              </CardHeader>
              <CardContent>
                {isLoading || latestLoading ? (
                  <div className="grid gap-3 sm:grid-cols-2">
                    {[0, 1, 2, 3, 4, 5].map((item) => (
                      <Skeleton key={item} className="h-14 w-full" />
                    ))}
                  </div>
                ) : !latestAudit ? (
                  <EmptyState title="No crawl data" description="Run an audit to inspect page weight, links and images." className="py-6" />
                ) : (
                  <div className="grid gap-3 sm:grid-cols-2">
                    <SnapshotRow icon={Code2} label="HTML length" value={`${formatNumber(latestAudit.technical.htmlLength)} chars`} />
                    <SnapshotRow icon={FileText} label="Page size" value={formatBytes(latestAudit.technical.pageSizeBytes)} />
                    <SnapshotRow icon={Clock3} label="Analysis time" value={formatMs(latestAudit.technical.elapsedMs)} />
                    <SnapshotRow icon={Link2} label="Internal links" value={formatNumber(latestAudit.technical.links.internal)} />
                    <SnapshotRow icon={Globe2} label="External links" value={formatNumber(latestAudit.technical.links.external)} />
                    <SnapshotRow
                      icon={ImageIcon}
                      label="Images with alt"
                      value={`${formatNumber(latestAudit.technical.images.withAlt)} / ${formatNumber(latestAudit.technical.images.total)}`}
                    />
                  </div>
                )}
                {latestAudit && (
                  <div className="mt-4 flex items-center gap-2 rounded-lg border border-border bg-surface px-3 py-2 text-xs text-muted">
                    <CheckCircle2 aria-hidden="true" className="h-3.5 w-3.5 shrink-0 text-success" />
                    Static HTML fetched from {displayUrl(latestAudit.finalUrl || latestAudit.url)}. JavaScript-rendered
                    DOM checks are reported as not performed when unavailable.
                  </div>
                )}
              </CardContent>
            </Card>
          </div>

          <div className="grid gap-4 xl:grid-cols-[1.4fr_0.6fr]">
            <Card>
              <CardHeader className="flex-row items-center justify-between gap-3">
                <CardTitle>Recent audits</CardTitle>
                <Link to="/audits" className="text-xs font-semibold text-primary hover:underline">
                  View all
                </Link>
              </CardHeader>
              <CardContent>
                <RecentAuditsTable audits={data?.recentAudits ?? []} isLoading={isLoading} query={auditQuery} />
              </CardContent>
            </Card>
            <div className="space-y-4">
              <DomainMetricsCard summary={data?.domainSummary ?? null} isLoading={isLoading} />
              <RankTrendWidget overview={data} isLoading={isLoading} error={overview.error} onRetry={overview.refresh} />
            </div>
          </div>
        </>
      )}
    </div>
  );
}

function SnapshotRow({
  icon: Icon,
  label,
  value,
}: {
  icon: typeof Code2;
  label: string;
  value: string;
}): JSX.Element {
  return (
    <div className="flex items-center gap-3 rounded-lg border border-border bg-surface px-3 py-2.5">
      <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-card text-muted shadow-sm">
        <Icon aria-hidden="true" className="h-4 w-4" />
      </span>
      <span className="min-w-0">
        <span className="block text-[0.65rem] font-semibold uppercase tracking-wide text-muted">{label}</span>
        <span className="block truncate text-sm font-semibold tabular-nums text-foreground">{value}</span>
      </span>
    </div>
  );
}
