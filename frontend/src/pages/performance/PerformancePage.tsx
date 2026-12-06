import { useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Activity,
  AlertTriangle,
  ArrowRight,
  CheckCircle2,
  Clock3,
  Code2,
  FileText,
  Gauge,
  Image as ImageIcon,
  Link2,
  Plus,
  Zap,
} from 'lucide-react';
import { api } from '../../services/api/endpoints';
import { useAsync } from '../../state/useAsync';
import { usePageRefresh } from '../../components/layout/AppShell';
import { PageHeader } from '../../components/layout/PageHeader';
import { ScoreRing } from '../../components/common/ScoreRing';
import { buttonVariants } from '../../components/ui/button';
import { Badge } from '../../components/ui/badge';
import { Card, CardContent, CardHeader, CardTitle } from '../../components/ui/card';
import { EmptyState } from '../../components/ui/empty-state';
import { ErrorState } from '../../components/ui/error-state';
import { Progress, toneForScore } from '../../components/ui/progress';
import { Select } from '../../components/ui/select';
import { Skeleton } from '../../components/ui/skeleton';
import { displayUrl, formatBytes, formatDateTime, formatMs, formatNumber } from '../../utils/format';
import { cn } from '../../utils/utils';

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

export function PerformancePage(): JSX.Element {
  const auditsState = useAsync((signal) => api.listAudits(0, 100, signal), []);
  const audits = auditsState.data?.items ?? [];
  const [auditId, setAuditId] = useState('');
  const selectedId = auditId || (audits[0]?.id ?? '');
  const reportState = useAsync(
    (signal) => (selectedId ? api.getAudit(selectedId, signal) : Promise.resolve(null)),
    [selectedId],
  );
  usePageRefresh(() => {
    auditsState.refresh();
    reportState.refresh();
  });

  const report = reportState.data;
  const performance = report?.categories.find((category) => category.key === 'performance') ?? null;
  const score = performance?.score ?? null;
  const healthTone = score === null ? 'primary' : toneForScore(score);
  const technical = report?.technical ?? null;
  const internal = technical?.links.internal ?? null;
  const external = technical?.links.external ?? null;
  const broken = technical?.links.broken ?? null;
  const isLoading = auditsState.status === 'loading' || reportState.status === 'loading';

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Performance"
        title="Technical performance"
        description="Page weight, response timing, link health and image coverage from your latest static-HTML audits."
        actions={
          <>
            <Link to="/audits" className={buttonVariants({ variant: 'secondary', size: 'sm' })}>
              Site audits
            </Link>
            <Link to="/audits/new" className={buttonVariants({ variant: 'brand', size: 'sm' })}>
              <Plus aria-hidden="true" className="h-4 w-4" />
              Run audit
            </Link>
          </>
        }
      />

      {auditsState.error && auditsState.data === null ? (
        <ErrorState error={auditsState.error} onRetry={auditsState.refresh} />
      ) : audits.length === 0 ? (
        <Card>
          <CardContent>
            <EmptyState
              icon={Gauge}
              title="No performance data yet"
              description="Run a site audit to measure page weight, response timing, links and image coverage for a real page."
              action={
                <Link to="/audits/new" className={buttonVariants({ variant: 'brand', size: 'sm' })}>
                  Run your first audit
                  <ArrowRight aria-hidden="true" className="h-4 w-4" />
                </Link>
              }
            />
          </CardContent>
        </Card>
      ) : (
        <>
          <Card>
            <CardContent className="flex flex-col gap-3 p-4 sm:flex-row sm:items-center sm:justify-between">
              <div className="min-w-0">
                <p className="text-sm font-semibold text-foreground">Selected audit</p>
                <p className="truncate text-sm text-muted">
                  {report ? displayUrl(report.finalUrl || report.url) : 'Loading audit…'}
                  {report && <span className="text-muted"> · {formatDateTime(report.checkedAt)}</span>}
                </p>
              </div>
              <Select
                aria-label="Audit"
                value={selectedId}
                onChange={(event) => setAuditId(event.target.value)}
                className="w-full sm:w-80"
              >
                {audits.map((audit) => (
                  <option key={audit.id} value={audit.id}>
                    {audit.url} · {formatDateTime(audit.checkedAt)}
                  </option>
                ))}
              </Select>
            </CardContent>
          </Card>

          {reportState.error && report === null ? (
            <ErrorState error={reportState.error} onRetry={reportState.refresh} />
          ) : isLoading || !report ? (
            <div className="grid gap-4 lg:grid-cols-[1.1fr_0.9fr]">
              <Skeleton className="h-64 w-full rounded-lg" />
              <Skeleton className="h-64 w-full rounded-lg" />
            </div>
          ) : (
            <>
              <div className="grid gap-4 xl:grid-cols-[1.05fr_0.95fr]">
                <Card className="relative overflow-hidden">
                  <div
                    className="pointer-events-none absolute -right-20 -top-24 h-64 w-64 rounded-full bg-brand-gradient opacity-[0.12] blur-3xl"
                    aria-hidden="true"
                  />
                  <CardContent className="relative flex flex-col items-center gap-6 p-5 sm:flex-row sm:p-6">
                    <ScoreRing score={score} size={150} strokeWidth={12} label="Performance signals score" />
                    <div className="min-w-0 flex-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <p className="text-[0.65rem] font-bold uppercase tracking-[0.2em] text-muted">
                          Performance signals
                        </p>
                        {score !== null && (
                          <span
                            className={cn(
                              'rounded-full px-2.5 py-1 text-[0.65rem] font-bold uppercase tracking-wide',
                              HEALTH_TONE[healthTone],
                            )}
                          >
                            {HEALTH_COPY[healthTone]}
                          </span>
                        )}
                      </div>
                      <p className="mt-2 text-2xl font-bold tracking-tight text-foreground">
                        {score !== null ? `${score} / ${performance?.maxScore ?? 100}` : 'Not measured'}
                      </p>
                      <p className="mt-2 text-sm leading-relaxed text-muted">
                        Performance Signals is one weighted category in the audit score. It covers measurable
                        static-HTML signals such as page weight, response status and timing.
                      </p>
                      {performance && (
                        <Progress
                          className="mt-4"
                          value={performance.score}
                          tone={toneForScore(performance.score)}
                          label="Performance category score"
                        />
                      )}
                      <div className="mt-4 flex flex-wrap items-center gap-2">
                        <Badge variant="neutral">Static HTML</Badge>
                        <Badge variant="neutral">HTTP {report.httpStatus}</Badge>
                        <Badge variant={technical && technical.images.total - technical.images.withAlt > 0 ? 'warning' : 'success'}>
                          {technical
                            ? `${formatNumber(technical.images.withAlt)} / ${formatNumber(technical.images.total)} images with alt`
                            : 'Image coverage unknown'}
                        </Badge>
                      </div>
                    </div>
                  </CardContent>
                </Card>

                <Card>
                  <CardHeader>
                    <CardTitle className="flex items-center gap-2">
                      <Activity aria-hidden="true" className="h-4 w-4 text-primary" />
                      Measured signals
                    </CardTitle>
                    <p className="text-xs text-muted">Values come from the selected audit, not a synthetic score.</p>
                  </CardHeader>
                  <CardContent className="grid gap-3 sm:grid-cols-2">
                    <SignalRow icon={FileText} label="Page size" value={formatBytes(technical?.pageSizeBytes)} />
                    <SignalRow icon={Code2} label="HTML length" value={`${formatNumber(technical?.htmlLength)} chars`} />
                    <SignalRow icon={Clock3} label="Analysis time" value={formatMs(technical?.elapsedMs)} />
                    <SignalRow icon={Zap} label="Redirects" value={formatNumber(report.redirects.length)} />
                    <SignalRow icon={Link2} label="Internal links" value={formatNumber(internal)} />
                    <SignalRow icon={Link2} label="External links" value={formatNumber(external)} />
                    <SignalRow
                      icon={broken && broken > 0 ? AlertTriangle : CheckCircle2}
                      label="Broken links"
                      value={formatNumber(broken)}
                      tone={broken && broken > 0 ? 'text-danger' : 'text-success'}
                    />
                    <SignalRow icon={ImageIcon} label="Images" value={formatNumber(technical?.images.total)} />
                  </CardContent>
                </Card>
              </div>

              <div className="grid gap-4 xl:grid-cols-2">
                <Card>
                  <CardHeader>
                    <CardTitle className="flex items-center gap-2">
                      <Gauge aria-hidden="true" className="h-4 w-4 text-primary" />
                      Core category scores
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="space-y-4">
                    {report.categories.map((category) => (
                      <div key={category.key} className="space-y-1.5">
                        <div className="flex items-baseline justify-between gap-3">
                          <span className="text-sm font-medium text-foreground">{category.label}</span>
                          <span className="text-sm tabular-nums text-muted">
                            <span className="font-semibold text-foreground">{category.score}</span>
                            <span className="text-xs"> / {category.maxScore}</span>
                          </span>
                        </div>
                        <Progress
                          value={category.score}
                          tone={toneForScore(category.score)}
                          label={`${category.label} score`}
                        />
                      </div>
                    ))}
                  </CardContent>
                </Card>

                <Card>
                  <CardHeader>
                    <CardTitle>Technical checks</CardTitle>
                    <p className="text-xs text-muted">
                      Open the full report to see every finding, severity and fix guide.
                    </p>
                  </CardHeader>
                  <CardContent className="space-y-3">
                    <Link
                      to={`/audits/${report.id}`}
                      className="flex items-center justify-between gap-3 rounded-lg border border-border bg-surface p-3 transition-colors hover:border-primary hover:bg-surface"
                    >
                      <span className="flex items-center gap-2 text-sm font-medium text-foreground">
                        <CheckCircle2 aria-hidden="true" className="h-4 w-4 text-success" />
                        {formatNumber(report.summary.passed)} checks passed
                      </span>
                      <ArrowRight aria-hidden="true" className="h-4 w-4 text-muted" />
                    </Link>
                    <Link
                      to={`/audits/${report.id}`}
                      className="flex items-center justify-between gap-3 rounded-lg border border-border bg-surface p-3 transition-colors hover:border-primary hover:bg-surface"
                    >
                      <span className="flex items-center gap-2 text-sm font-medium text-foreground">
                        <AlertTriangle aria-hidden="true" className="h-4 w-4 text-warning" />
                        {formatNumber(report.summary.warnings)} warnings · {formatNumber(report.summary.errors)} errors
                      </span>
                      <ArrowRight aria-hidden="true" className="h-4 w-4 text-muted" />
                    </Link>
                    <p className="rounded-lg border border-border bg-surface px-3 py-2 text-xs leading-relaxed text-muted">
                      Response timing is the measured analysis elapsed time, not a lab Core Web Vitals score.
                      PageSpeed data is only shown when a configured provider returns it.
                    </p>
                  </CardContent>
                </Card>
              </div>
            </>
          )}
        </>
      )}
    </div>
  );
}

function SignalRow({
  icon: Icon,
  label,
  value,
  tone,
}: {
  icon: typeof FileText;
  label: string;
  value: string;
  tone?: string;
}): JSX.Element {
  return (
    <div className="flex items-center gap-3 rounded-lg border border-border bg-surface px-3 py-2.5">
      <span className={cn('flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-card text-muted shadow-sm', tone)}>
        <Icon aria-hidden="true" className="h-4 w-4" />
      </span>
      <span className="min-w-0">
        <span className="block text-[0.65rem] font-semibold uppercase tracking-wide text-muted">{label}</span>
        <span className="block truncate text-sm font-semibold tabular-nums text-foreground">{value}</span>
      </span>
    </div>
  );
}
