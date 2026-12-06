import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import {
  AlertTriangle,
  ArrowLeft,
  Bot,
  CheckCircle2,
  Clock3,
  Code2,
  Download,
  ExternalLink,
  FileText,
  Gauge,
  Image as ImageIcon,
  Info,
  Link2,
  RotateCcw,
  ShieldCheck,
  XCircle,
} from 'lucide-react';
import { api } from '../../services/api/endpoints';
import { useAsync } from '../../state/useAsync';
import { usePageRefresh } from '../../components/layout/AppShell';
import { PageHeader } from '../../components/layout/PageHeader';
import { buttonVariants } from '../../components/ui/button';
import { Badge } from '../../components/ui/badge';
import { Card, CardContent, CardHeader, CardTitle } from '../../components/ui/card';
import { ErrorState } from '../../components/ui/error-state';
import { toneForScore } from '../../components/ui/progress';
import { Skeleton } from '../../components/ui/skeleton';
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from '../../components/ui/table';
import { AiCrawlerMatrix } from '../../components/ai/AiCrawlerMatrix';
import { CopyButton } from '../../components/common/CopyButton';
import { ScoreRing } from '../../components/common/ScoreRing';
import { ReaLocationCard } from '../../components/rea/ReaLocationCard';
import { ReaValuationCard } from '../../components/rea/ReaValuationCard';
import { countByPriority } from '../../components/common/SeverityBadge';
import { displayUrl, formatBytes, formatDateTime, formatMs, formatNumber } from '../../utils/format';
import { downloadCodingAgentBrief } from '../../utils/agentBrief';
import { cn } from '../../utils/utils';
import { AuditScopeNote } from './components/AuditScopeNote';
import { CategoryScores } from './components/CategoryScores';
import { FindingsAccordion } from './components/FindingsAccordion';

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

export function AuditReportPage(): JSX.Element {
  const { id = '' } = useParams<{ id: string }>();
  const [openGroups, setOpenGroups] = useState<string[]>([]);
  const { status, data, error, refresh } = useAsync((signal) => api.getAudit(id, signal), [id]);
  usePageRefresh(refresh);

  const isLoading = status === 'loading' && data === null;

  if (error && data === null) {
    return (
      <div className="space-y-6">
        <PageHeader
          eyebrow="Audit report"
          title="Audit report"
          actions={
            <Link to="/audits" className={buttonVariants({ variant: 'secondary' })}>
              <ArrowLeft aria-hidden="true" className="h-4 w-4" />
              All audits
            </Link>
          }
        />
        <ErrorState error={error} onRetry={refresh} />
      </div>
    );
  }

  if (isLoading || !data) {
    return (
      <div className="space-y-6">
        <PageHeader eyebrow="Audit report" title="Audit report" />
        <Skeleton className="h-48 w-full rounded-lg" />
        <Skeleton className="h-72 w-full rounded-lg" />
      </div>
    );
  }

  const counts = countByPriority(data.findings);
  const countFor = (key: string) => counts.find((entry) => entry.priority === key)?.count ?? 0;
  const errors = countFor('error');
  const warnings = countFor('warning');
  const notices = countFor('notice');
  const unavailable = countFor('unavailable');
  const healthTone = toneForScore(data.seoScore);
  const aiCrawlers = data.aiCrawlers ?? [];
  const allowedCrawlers = aiCrawlers.filter((crawler) => crawler.status === 'allowed').length;
  const blockedCrawlers = aiCrawlers.filter((crawler) => crawler.status === 'blocked').length;

  const toggleGroup = (groupId: string) => {
    setOpenGroups((current) =>
      current.includes(groupId) ? current.filter((id) => id !== groupId) : [...current, groupId],
    );
  };

  const focusGroup = (groupId: string) => {
    setOpenGroups((current) => (current.includes(groupId) ? current : [...current, groupId]));
    window.requestAnimationFrame(() => {
      document
        .getElementById(`finding-group-${groupId}`)
        ?.scrollIntoView({ behavior: 'smooth', block: 'start' });
    });
  };

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Audit report"
        title={displayUrl(data.finalUrl || data.url)}
        description={
          <>
            Checked {formatDateTime(data.checkedAt)}
            <span className="px-1.5">·</span>
            HTTP {data.httpStatus}
            <span className="px-1.5">·</span>
            Audit id <span className="font-mono text-xs text-foreground">{data.id}</span>
          </>
        }
        actions={
          <>
            <button
              type="button"
              className={buttonVariants({ variant: 'secondary' })}
              onClick={() => downloadCodingAgentBrief(data)}
              title="Download a structured fix brief grouped by page template"
            >
              <Download aria-hidden="true" className="h-4 w-4" />
              Export for Coding Agents
            </button>
            <CopyButton value={data.id} label="Copy audit id" />
            <a
              href={data.finalUrl}
              target="_blank"
              rel="noreferrer noopener"
              className={buttonVariants({ variant: 'secondary' })}
            >
              <ExternalLink aria-hidden="true" className="h-4 w-4" />
              Open page
            </a>
            <Link
              to={`/audits/new?url=${encodeURIComponent(data.finalUrl || data.url)}&run=1`}
              className={buttonVariants({ variant: 'brand' })}
            >
              <RotateCcw aria-hidden="true" className="h-4 w-4" />
              Re-run audit
            </Link>
            <Link to="/audits" className={buttonVariants({ variant: 'secondary' })}>
              <ArrowLeft aria-hidden="true" className="h-4 w-4" />
              All audits
            </Link>
          </>
        }
      />

      <div className="grid gap-4 xl:grid-cols-[1.2fr_0.8fr]">
        <Card className="relative overflow-hidden">
          <div
            className="pointer-events-none absolute -right-20 -top-24 h-64 w-64 rounded-full bg-brand-gradient opacity-[0.12] blur-3xl"
            aria-hidden="true"
          />
          <CardContent className="relative flex flex-col gap-6 p-5 sm:p-6 md:flex-row md:items-center">
            <div className="flex flex-col items-center gap-3">
              <ScoreRing score={data.seoScore} size={158} strokeWidth={12} label="Site health" />
              <span className={cn('rounded-full px-3 py-1 text-[0.68rem] font-bold uppercase tracking-wide', HEALTH_TONE[healthTone])}>
                {HEALTH_COPY[healthTone]}
              </span>
            </div>
            <div className="min-w-0 flex-1">
              <div className="flex flex-wrap items-center gap-2">
                <p className="text-[0.65rem] font-bold uppercase tracking-[0.2em] text-muted">Site health score</p>
                <Badge variant="neutral">{formatNumber(data.summary.total)} checks</Badge>
              </div>
              <h2 className="mt-2 text-2xl font-bold tracking-tight text-foreground">
                {data.seoScore} / 100
              </h2>
              <p className="mt-2 max-w-xl text-sm leading-relaxed text-muted">
                Errors have the highest impact. Warnings are medium impact. Notices are informational and never
                reduce the core health score. Every finding includes a plain-English fix.
              </p>
              <div className="mt-4 grid grid-cols-2 gap-2 sm:grid-cols-4">
                <SeverityButton
                  label="Errors"
                  value={errors}
                  icon={XCircle}
                  tone="text-danger"
                  bg="bg-danger-bg"
                  active={openGroups.includes('priority-error')}
                  onClick={() => focusGroup('priority-error')}
                />
                <SeverityButton
                  label="Warnings"
                  value={warnings}
                  icon={AlertTriangle}
                  tone="text-warning"
                  bg="bg-warning-bg"
                  active={openGroups.includes('priority-warning')}
                  onClick={() => focusGroup('priority-warning')}
                />
                <SeverityButton
                  label="Notices"
                  value={notices}
                  icon={Info}
                  tone="text-info"
                  bg="bg-info-bg"
                  active={openGroups.includes('priority-notice')}
                  onClick={() => focusGroup('priority-notice')}
                />
                <SeverityButton
                  label="Passed"
                  value={data.summary.passed}
                  icon={CheckCircle2}
                  tone="text-success"
                  bg="bg-success-bg"
                  active={openGroups.includes('priority-passed')}
                  onClick={() => focusGroup('priority-passed')}
                />
              </div>
            </div>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <ShieldCheck aria-hidden="true" className="h-4 w-4 text-primary" />
              Category scores
            </CardTitle>
            <p className="text-xs text-muted">Weighted performance across the checks in this audit.</p>
          </CardHeader>
          <CardContent>
            <CategoryScores categories={data.categories} />
          </CardContent>
        </Card>
      </div>

      <div className="grid gap-4 xl:grid-cols-2">
        <ReaValuationCard rea={data.rea} />
        <ReaLocationCard rea={data.rea} />
      </div>

      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <SnapshotTile icon={FileText} label="Page size" value={formatBytes(data.technical.pageSizeBytes)} hint={`${formatNumber(data.technical.htmlLength)} HTML chars`} />
        <SnapshotTile icon={Clock3} label="Response / analysis" value={formatMs(data.technical.elapsedMs)} hint={`${data.redirects.length} redirect${data.redirects.length === 1 ? '' : 's'}`} />
        <SnapshotTile
          icon={Link2}
          label="Links"
          value={`${formatNumber(data.technical.links.internal)} internal`}
          hint={`${formatNumber(data.technical.links.external)} external · ${formatNumber(data.technical.links.broken)} broken`}
        />
        <SnapshotTile
          icon={ImageIcon}
          label="Images with alt"
          value={`${formatNumber(data.technical.images.withAlt)} / ${formatNumber(data.technical.images.total)}`}
          hint="Alt coverage on the audited page"
        />
      </div>

      <Card>
        <CardHeader className="flex-row items-start justify-between gap-4 space-y-0">
          <div>
            <CardTitle className="flex items-center gap-2">
              <Bot aria-hidden="true" className="h-4 w-4 text-primary" />
              AI crawler accessibility
            </CardTitle>
            <p className="mt-1 max-w-2xl text-sm text-muted">
              robots.txt permission for the AI crawlers that can be checked from this page&apos;s
              evidence. Allowed means crawl permission, not a citation or ranking.
            </p>
          </div>
          <div className="flex shrink-0 flex-wrap justify-end gap-2">
            <Badge variant="success">{formatNumber(allowedCrawlers)} allowed</Badge>
            <Badge variant={blockedCrawlers > 0 ? 'danger' : 'neutral'}>
              {formatNumber(blockedCrawlers)} blocked
            </Badge>
          </div>
        </CardHeader>
        <CardContent className="pt-0">
          <AiCrawlerMatrix crawlers={aiCrawlers} />
        </CardContent>
      </Card>

      <Card id="findings" className="scroll-mt-24">
        <CardHeader className="gap-3">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div>
              <CardTitle className="flex items-center gap-2">
                <Code2 aria-hidden="true" className="h-4 w-4 text-primary" />
                Issues and checks
              </CardTitle>
              <p className="mt-1 max-w-2xl text-sm text-muted">
                {formatNumber(data.findings.length)} findings. Expand a severity or category to review its checks
                inline, then open an issue for affected URLs and its remediation guide.
              </p>
            </div>
            <Badge variant="primary">{formatNumber(data.findings.length)} total</Badge>
          </div>
        </CardHeader>
        <CardContent>
          <FindingsAccordion
            findings={data.findings}
            categories={data.categories}
            openGroups={openGroups}
            onToggleGroup={toggleGroup}
          />
        </CardContent>
      </Card>

      <AuditScopeNote scope={data.analysisScope} />

      <Card>
        <CardHeader>
          <CardTitle className="flex items-center gap-2">
            <Gauge aria-hidden="true" className="h-4 w-4 text-primary" />
            Technical details
          </CardTitle>
        </CardHeader>
        <CardContent>
          <div className="grid gap-x-8 lg:grid-cols-2">
            <Table>
              <TableBody>
                <TableRow>
                  <TableCell className="w-48 text-muted">HTTP status</TableCell>
                  <TableCell className="tabular-nums">{data.httpStatus}</TableCell>
                </TableRow>
                <TableRow>
                  <TableCell className="text-muted">Final URL</TableCell>
                  <TableCell className="break-all">{data.finalUrl}</TableCell>
                </TableRow>
                <TableRow>
                  <TableCell className="text-muted">Redirects</TableCell>
                  <TableCell className="tabular-nums">{data.redirects.length}</TableCell>
                </TableRow>
                <TableRow>
                  <TableCell className="text-muted">Page size</TableCell>
                  <TableCell className="tabular-nums">{formatBytes(data.technical.pageSizeBytes)}</TableCell>
                </TableRow>
                <TableRow>
                  <TableCell className="text-muted">HTML length</TableCell>
                  <TableCell className="tabular-nums">{formatNumber(data.technical.htmlLength)} characters</TableCell>
                </TableRow>
              </TableBody>
            </Table>
            <Table>
              <TableBody>
                <TableRow>
                  <TableCell className="w-48 text-muted">Links (internal / external / broken)</TableCell>
                  <TableCell className="tabular-nums">
                    {formatNumber(data.technical.links.internal)} / {formatNumber(data.technical.links.external)} /{' '}
                    {formatNumber(data.technical.links.broken)}
                  </TableCell>
                </TableRow>
                <TableRow>
                  <TableCell className="text-muted">Images (total / with alt)</TableCell>
                  <TableCell className="tabular-nums">
                    {formatNumber(data.technical.images.total)} / {formatNumber(data.technical.images.withAlt)}
                  </TableCell>
                </TableRow>
                <TableRow>
                  <TableCell className="text-muted">Analysis time</TableCell>
                  <TableCell className="tabular-nums">{formatMs(data.technical.elapsedMs)}</TableCell>
                </TableRow>
                <TableRow>
                  <TableCell className="text-muted">Not performed</TableCell>
                  <TableCell className="tabular-nums">{formatNumber(unavailable)} checks</TableCell>
                </TableRow>
              </TableBody>
            </Table>
          </div>

          {data.redirects.length > 0 && (
            <div className="mt-5">
              <p className="mb-2 text-sm font-medium text-foreground">Redirect chain</p>
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>From</TableHead>
                    <TableHead>To</TableHead>
                    <TableHead className="text-right">Status</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {data.redirects.map((redirect, index) => (
                    <TableRow key={`${redirect.from}-${index}`}>
                      <TableCell className="max-w-[18rem] truncate" title={redirect.from}>
                        {redirect.from}
                      </TableCell>
                      <TableCell className="max-w-[18rem] truncate" title={redirect.to}>
                        {redirect.to}
                      </TableCell>
                      <TableCell className="text-right tabular-nums">{redirect.status}</TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </div>
          )}
        </CardContent>
      </Card>
    </div>
  );
}

function SeverityButton({
  label,
  value,
  icon: Icon,
  tone,
  bg,
  active,
  onClick,
}: {
  label: string;
  value: number;
  icon: typeof XCircle;
  tone: string;
  bg: string;
  active: boolean;
  onClick: () => void;
}): JSX.Element {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-pressed={active}
      className={cn(
        'rounded-lg border border-border bg-surface p-2.5 text-left transition-colors hover:border-primary hover:bg-surface focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ring)]',
        active && 'border-primary bg-primary-bg',
      )}
    >
      <span className="flex items-center gap-1.5">
        <span className={cn('flex h-5 w-5 items-center justify-center rounded', bg)}>
          <Icon aria-hidden="true" className={cn('h-3.5 w-3.5', tone)} />
        </span>
        <span className="text-[0.62rem] font-bold uppercase tracking-wide text-muted">{label}</span>
      </span>
      <span className="mt-1 block text-lg font-bold tabular-nums text-foreground">{formatNumber(value)}</span>
    </button>
  );
}

function SnapshotTile({
  icon: Icon,
  label,
  value,
  hint,
}: {
  icon: typeof FileText;
  label: string;
  value: string;
  hint: string;
}): JSX.Element {
  return (
    <div className="glass-card rounded-2xl p-4">
      <div className="flex items-center justify-between gap-2">
        <p className="text-[0.64rem] font-semibold uppercase tracking-[0.16em] text-muted">{label}</p>
        <span className="flex h-8 w-8 items-center justify-center rounded-xl bg-primary-bg text-primary">
          <Icon aria-hidden="true" className="h-4 w-4" />
        </span>
      </div>
      <p className="mt-2 text-xl font-bold tracking-tight tabular-nums text-foreground">{value}</p>
      <p className="mt-1 text-xs text-muted">{hint}</p>
    </div>
  );
}
