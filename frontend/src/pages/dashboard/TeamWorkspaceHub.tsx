import { useMemo, useState } from 'react';
import {
  ArrowDownToLine,
  Bot,
  CheckCircle2,
  Circle,
  Clock3,
  Download,
  Eye,
  EyeOff,
  Gauge,
  Link2,
  Search,
  Target,
  Users,
} from 'lucide-react';
import type { AuditReport, DomainSummary, OverviewRecentAudit } from '../../types/api';
import { csvFilename, downloadCsv } from '../../utils/csv';
import { formatNumber, formatRelativeTime } from '../../utils/format';
import { priorityOf } from '../../components/common/SeverityBadge';
import { Badge } from '../../components/ui/badge';
import { Button } from '../../components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '../../components/ui/card';
import { Select } from '../../components/ui/select';
import { cn } from '../../utils/utils';

type TeamRole = 'SEO strategist' | 'Technical SEO' | 'Content lead';
type WorkflowStatus = 'Queued' | 'In progress' | 'Done';
type DashboardMetric = 'authority' | 'organic' | 'paid' | 'referrals' | 'backlinks' | 'ai' | 'citations';

interface WorkflowState {
  role: TeamRole;
  status: WorkflowStatus;
}

interface TeamSnapshot {
  role: TeamRole;
  workflows: Record<string, WorkflowState>;
  visibleMetrics: DashboardMetric[];
}

const STORAGE_KEY = 'sitelens.team-dashboard.v1';
const ROLES: TeamRole[] = ['SEO strategist', 'Technical SEO', 'Content lead'];
const STATUSES: WorkflowStatus[] = ['Queued', 'In progress', 'Done'];

const METRICS: Array<{
  key: DashboardMetric;
  label: string;
  icon: typeof Target;
  value: (domain: DomainSummary | null, audit: AuditReport | null) => string;
  hint: (domain: DomainSummary | null, audit: AuditReport | null) => string;
}> = [
  {
    key: 'authority',
    label: 'Authority score',
    icon: Target,
    value: (domain) => formatMetric(domain?.domainRank),
    hint: (domain) => domain?.configured ? `${domain.metricName} · ${domain.provider}` : 'Connect a domain provider',
  },
  {
    key: 'organic',
    label: 'Organic traffic',
    icon: Search,
    value: () => 'Unavailable',
    hint: () => 'Not returned by the connected providers',
  },
  {
    key: 'paid',
    label: 'Paid traffic',
    icon: Gauge,
    value: () => 'Unavailable',
    hint: () => 'Not returned by the connected providers',
  },
  {
    key: 'referrals',
    label: 'Referring domains',
    icon: Users,
    value: (domain) => formatMetric(domain?.referringDomains),
    hint: (domain) => domain?.domain ?? 'No domain snapshot yet',
  },
  {
    key: 'backlinks',
    label: 'Backlinks',
    icon: Link2,
    value: (domain) => formatMetric(domain?.backlinks),
    hint: (domain) => domain?.domain ?? 'No domain snapshot yet',
  },
  {
    key: 'ai',
    label: 'AI crawler access',
    icon: Bot,
    value: (_domain, audit) => {
      const crawlers = audit?.aiCrawlers;
      if (!crawlers?.length) return 'Unavailable';
      return `${crawlers.filter((crawler) => crawler.status === 'allowed').length}/${crawlers.length}`;
    },
    hint: (_domain, audit) => audit?.aiCrawlers?.length ? 'Allowed crawlers · latest audit' : 'No crawler evidence yet',
  },
  {
    key: 'citations',
    label: 'AI cited pages',
    icon: Bot,
    value: () => 'Unavailable',
    hint: () => 'Live answer citations are not measured',
  },
];

const DEFAULT_METRICS: DashboardMetric[] = ['authority', 'organic', 'paid', 'referrals', 'backlinks', 'ai', 'citations'];

function isRole(value: unknown): value is TeamRole {
  return typeof value === 'string' && ROLES.includes(value as TeamRole);
}

function isStatus(value: unknown): value is WorkflowStatus {
  return typeof value === 'string' && STATUSES.includes(value as WorkflowStatus);
}

function readSnapshot(): TeamSnapshot {
  const fallback: TeamSnapshot = {
    role: ROLES[0],
    workflows: {},
    visibleMetrics: DEFAULT_METRICS,
  };
  try {
    const stored: unknown = JSON.parse(window.localStorage.getItem(STORAGE_KEY) ?? 'null');
    if (!stored || typeof stored !== 'object') return fallback;
    const candidate = stored as Partial<TeamSnapshot>;
    const workflows: Record<string, WorkflowState> = {};
    if (candidate.workflows && typeof candidate.workflows === 'object') {
      for (const [key, state] of Object.entries(candidate.workflows)) {
        if (state && isRole(state.role) && isStatus(state.status)) workflows[key] = state;
      }
    }
    const visibleMetrics = Array.isArray(candidate.visibleMetrics)
      ? candidate.visibleMetrics.filter((metric): metric is DashboardMetric =>
          DEFAULT_METRICS.includes(metric as DashboardMetric),
        )
      : DEFAULT_METRICS;
    return {
      role: isRole(candidate.role) ? candidate.role : fallback.role,
      workflows,
      visibleMetrics,
    };
  } catch {
    return fallback;
  }
}

function formatMetric(value: number | null | undefined): string {
  return value === null || value === undefined ? 'Unavailable' : formatNumber(value);
}

function suggestedRole(category: string): TeamRole {
  const normalized = category.toLowerCase();
  if (normalized.includes('content') || normalized.includes('metadata') || normalized.includes('semantic')) {
    return 'Content lead';
  }
  if (normalized.includes('crawl') || normalized.includes('technical') || normalized.includes('performance') || normalized.includes('link')) {
    return 'Technical SEO';
  }
  return 'SEO strategist';
}

function downloadJson(filename: string, value: unknown): void {
  const blob = new Blob([JSON.stringify(value, null, 2)], { type: 'application/json;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = filename;
  document.body.appendChild(anchor);
  anchor.click();
  document.body.removeChild(anchor);
  URL.revokeObjectURL(url);
}

export interface TeamWorkspaceHubProps {
  domain: DomainSummary | null;
  audit: AuditReport | null;
  recentAudits: OverviewRecentAudit[];
}

export function TeamWorkspaceHub({ domain, audit, recentAudits }: TeamWorkspaceHubProps): JSX.Element {
  const [snapshot, setSnapshot] = useState<TeamSnapshot>(readSnapshot);
  const [showAllRoles, setShowAllRoles] = useState(false);

  const findings = useMemo(
    () => (audit?.findings ?? []).filter((finding) => ['error', 'warning'].includes(priorityOf(finding))),
    [audit],
  );
  const tasks = findings.map((finding) => {
    const key = `${audit?.id ?? 'latest'}:${finding.id}`;
    const workflow = snapshot.workflows[key] ?? {
      role: suggestedRole(finding.category),
      status: 'Queued' as const,
    };
    return { key, finding, workflow };
  });
  const visibleTasks = showAllRoles ? tasks : tasks.filter((task) => task.workflow.role === snapshot.role);
  const completedTasks = tasks.filter((task) => task.workflow.status === 'Done').length;
  const activeTasks = tasks.filter((task) => task.workflow.status === 'In progress').length;

  const updateSnapshot = (next: TeamSnapshot) => {
    setSnapshot(next);
    try {
      window.localStorage.setItem(STORAGE_KEY, JSON.stringify(next));
    } catch {
      // Keep this dashboard session usable if browser storage is unavailable.
    }
  };

  const updateWorkflow = (key: string, update: Partial<WorkflowState>) => {
    const current = snapshot.workflows[key] ?? {
      role: tasks.find((task) => task.key === key)?.workflow.role ?? ROLES[0],
      status: 'Queued' as const,
    };
    updateSnapshot({
      ...snapshot,
      workflows: {
        ...snapshot.workflows,
        [key]: { ...current, ...update },
      },
    });
  };

  const toggleMetric = (metric: DashboardMetric) => {
    const visibleMetrics = snapshot.visibleMetrics.includes(metric)
      ? snapshot.visibleMetrics.filter((item) => item !== metric)
      : [...snapshot.visibleMetrics, metric];
    updateSnapshot({ ...snapshot, visibleMetrics });
  };

  const exportRows = [
    ...METRICS
      .filter((metric) => snapshot.visibleMetrics.includes(metric.key))
      .map((metric) => ({
        section: 'Domain metrics',
        name: metric.label,
        value: metric.value(domain, audit),
        owner: '',
        status: '',
      })),
    ...recentAudits.map((item) => ({
      section: 'Recent audits',
      name: item.url,
      value: `${item.seoScore}/100`,
      owner: '',
      status: `${item.criticalCount} critical · ${item.warningCount} warnings`,
    })),
    ...tasks.map((task) => ({
      section: 'Workflow',
      name: task.finding.label,
      value: task.finding.severity,
      owner: task.workflow.role,
      status: task.workflow.status,
    })),
  ];

  const exportData = {
    exportedAt: new Date().toISOString(),
    note: 'Organic and paid traffic are not returned by the connected providers. AI crawler access is robots.txt evidence, not AI search citations.',
    selectedRole: showAllRoles ? 'All roles' : snapshot.role,
    metrics: METRICS.filter((metric) => snapshot.visibleMetrics.includes(metric.key)).map((metric) => ({
      name: metric.label,
      value: metric.value(domain, audit),
      detail: metric.hint(domain, audit),
    })),
    recentAudits,
    workflow: tasks.map((task) => ({
      finding: task.finding.label,
      severity: task.finding.severity,
      category: task.finding.category,
      owner: task.workflow.role,
      status: task.workflow.status,
    })),
  };

  return (
    <section aria-labelledby="team-workspace-title" className="space-y-4">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <p className="text-xs font-semibold uppercase tracking-wide text-muted">Team workspace</p>
          <h2 id="team-workspace-title" className="mt-1 text-lg font-semibold text-foreground">Domain pulse & team queue</h2>
          <p className="mt-1 max-w-2xl text-sm text-muted">
            Provider-backed signals, audit work and team-role views in one place.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <div className="flex items-center gap-2">
            <label htmlFor="team-role-view" className="text-xs font-medium text-muted">Role view</label>
            <Select
              id="team-role-view"
              aria-label="Team role view"
              value={showAllRoles ? 'All roles' : snapshot.role}
              onChange={(event) => {
                if (event.target.value === 'All roles') setShowAllRoles(true);
                else {
                  updateSnapshot({ ...snapshot, role: event.target.value as TeamRole });
                  setShowAllRoles(false);
                }
              }}
              className="w-40"
            >
              <option>All roles</option>
              {ROLES.map((role) => <option key={role}>{role}</option>)}
            </Select>
          </div>
          <details className="relative">
            <summary className="flex h-9 cursor-pointer list-none items-center gap-2 rounded-xl border border-border bg-surface/60 px-3 text-xs font-semibold text-foreground hover:bg-surface">
              <Eye aria-hidden="true" className="h-3.5 w-3.5" />
              Customize cards
            </summary>
            <div className="absolute right-0 z-20 mt-2 w-56 rounded-xl border border-border bg-background p-3 shadow-xl">
              <p className="mb-2 text-xs font-semibold text-foreground">Show domain cards</p>
              <div className="space-y-2">
                {METRICS.map((metric) => (
                  <label key={metric.key} className="flex cursor-pointer items-center gap-2 text-xs text-muted">
                    <input
                      type="checkbox"
                      checked={snapshot.visibleMetrics.includes(metric.key)}
                      onChange={() => toggleMetric(metric.key)}
                      className="h-3.5 w-3.5 accent-primary"
                    />
                    {metric.label}
                  </label>
                ))}
              </div>
            </div>
          </details>
          <Button
            variant="secondary"
            size="sm"
            onClick={() => downloadCsv(csvFilename('sitelens-team-dashboard'), ['section', 'name', 'value', 'owner', 'status'], exportRows.map((row) => [row.section, row.name, row.value, row.owner, row.status]))}
          >
            <Download aria-hidden="true" className="h-3.5 w-3.5" />
            CSV
          </Button>
          <Button
            variant="secondary"
            size="sm"
            onClick={() => downloadJson(`sitelens-team-dashboard-${new Date().toISOString().slice(0, 10)}.json`, exportData)}
          >
            <ArrowDownToLine aria-hidden="true" className="h-3.5 w-3.5" />
            JSON
          </Button>
        </div>
      </div>

      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
        {METRICS.filter((metric) => snapshot.visibleMetrics.includes(metric.key)).map((metric) => {
          const Icon = metric.icon;
          return (
            <Card key={metric.key} className="hover-lift">
              <CardContent className="flex items-start justify-between gap-3 p-4">
                <div className="min-w-0">
                  <p className="text-xs font-semibold uppercase tracking-wide text-muted">{metric.label}</p>
                  <p className="mt-2 truncate text-xl font-bold tabular-nums text-foreground">{metric.value(domain, audit)}</p>
                  <p className="mt-1 truncate text-xs text-muted">{metric.hint(domain, audit)}</p>
                </div>
                <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-primary-bg text-primary">
                  <Icon aria-hidden="true" className="h-4 w-4" />
                </span>
              </CardContent>
            </Card>
          );
        })}
        {snapshot.visibleMetrics.length === 0 && (
          <div className="col-span-full rounded-xl border border-dashed border-border px-4 py-6 text-center">
            <p className="text-sm text-muted">All domain cards are hidden.</p>
            <button
              type="button"
              onClick={() => updateSnapshot({ ...snapshot, visibleMetrics: DEFAULT_METRICS })}
              className="mt-2 text-xs font-semibold text-primary hover:underline"
            >
              Restore all cards
            </button>
          </div>
        )}
      </div>

      <Card>
        <CardHeader className="flex-row flex-wrap items-start justify-between gap-3 space-y-0">
          <div className="space-y-1">
            <CardTitle className="flex items-center gap-2">
              <Users aria-hidden="true" className="h-4 w-4 text-primary" />
              Audit workflow
            </CardTitle>
            <p className="text-xs text-muted">Prioritized from the latest audit. Assign a role and track each fix.</p>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <Badge variant="neutral">{tasks.length - completedTasks} open findings</Badge>
            <Badge variant="primary">{activeTasks} in progress</Badge>
            <Badge variant="success">{completedTasks} done</Badge>
          </div>
        </CardHeader>
        <CardContent className="space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-border bg-surface/60 px-3 py-2">
            <p className="text-xs text-muted">
              {showAllRoles ? 'Showing the entire team queue' : `Showing work for ${snapshot.role}`}
              {audit ? ` · ${formatRelativeTime(audit.checkedAt)}` : ''}
            </p>
            <button
              type="button"
              onClick={() => setShowAllRoles((current) => !current)}
              className="inline-flex items-center gap-1.5 text-xs font-semibold text-primary hover:underline"
            >
              {showAllRoles ? <EyeOff aria-hidden="true" className="h-3.5 w-3.5" /> : <Eye aria-hidden="true" className="h-3.5 w-3.5" />}
              {showAllRoles ? 'Filter by role' : 'Show all roles'}
            </button>
          </div>

          {!audit ? (
            <p className="rounded-lg border border-dashed border-border px-4 py-6 text-center text-sm text-muted">
              Run an audit to create a prioritized team workflow.
            </p>
          ) : visibleTasks.length === 0 ? (
            <div className="flex items-center justify-center gap-2 rounded-lg border border-dashed border-border px-4 py-6 text-sm text-muted">
              <CheckCircle2 aria-hidden="true" className="h-4 w-4 text-success" />
              {tasks.length === 0 ? 'No priority findings in the latest audit.' : 'No findings assigned to this role.'}
            </div>
          ) : (
            <ul className="divide-y divide-border">
              {visibleTasks.slice(0, 8).map(({ key, finding, workflow }) => (
                <li key={key} className="grid gap-3 py-3 first:pt-0 last:pb-0 md:grid-cols-[minmax(0,1fr)_10rem_10rem] md:items-center">
                  <div className="flex min-w-0 items-start gap-2.5">
                    {workflow.status === 'Done'
                      ? <CheckCircle2 aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-success" />
                      : workflow.status === 'In progress'
                        ? <Clock3 aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-primary" />
                        : <Circle aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-muted" />}
                    <span className="min-w-0">
                      <span className="flex flex-wrap items-center gap-2">
                        <span className="truncate text-sm font-medium text-foreground">{finding.label}</span>
                        <Badge variant={priorityOf(finding) === 'error' ? 'danger' : 'warning'}>
                          {priorityOf(finding)}
                        </Badge>
                      </span>
                      <span className="mt-1 block truncate text-xs text-muted">{finding.message}</span>
                    </span>
                  </div>
                  <Select
                    aria-label={`Assign ${finding.label}`}
                    value={workflow.role}
                    onChange={(event) => updateWorkflow(key, { role: event.target.value as TeamRole })}
                    className={cn('w-full')}
                  >
                    {ROLES.map((role) => <option key={role}>{role}</option>)}
                  </Select>
                  <Select
                    aria-label={`Status for ${finding.label}`}
                    value={workflow.status}
                    onChange={(event) => updateWorkflow(key, { status: event.target.value as WorkflowStatus })}
                    className="w-full"
                  >
                    {STATUSES.map((status) => <option key={status}>{status}</option>)}
                  </Select>
                </li>
              ))}
            </ul>
          )}
          {tasks.length > 8 && (
            <p className="text-xs text-muted">Showing the first 8 of {tasks.length} prioritized findings. Exports include the full queue.</p>
          )}
          <p className="border-t border-border pt-3 text-xs text-muted">
            Team role, assignments and statuses are saved in this browser only; they are not shared with other users or enforced as account permissions.
          </p>
        </CardContent>
      </Card>
    </section>
  );
}
