import { useEffect, useState, type FormEvent } from 'react';
import { ArrowUpRight, Check, ChevronDown, CircleHelp, Globe2, LoaderCircle, Plus, X } from 'lucide-react';
import { Link } from 'react-router-dom';
import { useAuthGatekeeper } from '../../components/gate/AuthGatekeeper';
import { Button, buttonVariants } from '../../components/ui/button';
import { Card, CardContent } from '../../components/ui/card';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { api } from '../../services/api/endpoints';
import { toApiError } from '../../services/api/errors';
import type { AuditReport } from '../../types/api';
import { validateAuditUrl } from '../../utils/validation';

const STORAGE_KEY = 'sitelens.projects.v1';

interface Project {
  id: string;
  name: string;
  url: string;
  auditId: string;
  siteHealth: number;
  checkedAt: string;
  competitorUrl: string | null;
  shareWhenCreated: boolean;
}

function readProjects(): Project[] {
  try {
    const stored: unknown = JSON.parse(window.localStorage.getItem(STORAGE_KEY) ?? '[]');
    return Array.isArray(stored)
      ? stored.filter((item): item is Project =>
          typeof item?.id === 'string' && typeof item?.url === 'string' && typeof item?.auditId === 'string',
        )
      : [];
  } catch {
    return [];
  }
}

function hostFor(value: string): string {
  try {
    return new URL(value).hostname.replace(/^www\./, '');
  } catch {
    return value;
  }
}

export function ProjectOverview({ onCreated }: { onCreated: () => void }): JSX.Element {
  const { gate } = useAuthGatekeeper();
  const [projects, setProjects] = useState<Project[]>(readProjects);
  const [dialogOpen, setDialogOpen] = useState(false);
  const [domain, setDomain] = useState('');
  const [name, setName] = useState('');
  const [competitorsEnabled, setCompetitorsEnabled] = useState(false);
  const [competitorUrl, setCompetitorUrl] = useState('');
  const [shareWhenCreated, setShareWhenCreated] = useState(false);
  const [fieldError, setFieldError] = useState<string | null>(null);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [pendingName, setPendingName] = useState<string | null>(null);

  useEffect(() => {
    if (!dialogOpen) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape' && !submitting) setDialogOpen(false);
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [dialogOpen, submitting]);

  const closeDialog = () => {
    if (submitting) return;
    setDialogOpen(false);
    setFieldError(null);
    setSubmitError(null);
  };

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const rawDomain = domain.trim();
    const targetUrl = /^https?:\/\//i.test(rawDomain) ? rawDomain : `https://${rawDomain}`;
    const validationMessage = validateAuditUrl(targetUrl);
    setFieldError(validationMessage);
    setSubmitError(null);
    if (validationMessage) return;

    const projectName = name.trim() || hostFor(targetUrl);
    setPendingName(projectName);
    setSubmitting(true);
    const allowed = await gate(async () => {
      try {
        const report: AuditReport = await api.createAudit({ url: targetUrl });
        const project: Project = {
          id: report.id,
          name: projectName,
          url: report.finalUrl || report.url,
          auditId: report.id,
          siteHealth: report.seoScore,
          checkedAt: report.checkedAt,
          competitorUrl: competitorsEnabled && competitorUrl.trim() ? competitorUrl.trim() : null,
          shareWhenCreated,
        };
        setProjects((current) => {
          const next = [project, ...current.filter((item) => item.url !== project.url)];
          try {
            window.localStorage.setItem(STORAGE_KEY, JSON.stringify(next));
          } catch {
            // Keep the project available in this page when storage is unavailable.
          }
          return next;
        });
        setDialogOpen(false);
        setDomain('');
        setName('');
        setCompetitorUrl('');
        setCompetitorsEnabled(false);
        setShareWhenCreated(false);
        onCreated();
      } catch (error) {
        setSubmitError(toApiError(error).message);
      }
    });
    setSubmitting(false);
    setPendingName(null);
    if (!allowed) setSubmitError(null);
  };

  return (
    <section aria-labelledby="projects-title" className="space-y-3">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <p className="text-xs font-semibold uppercase tracking-wide text-muted">Workspace</p>
          <h2 id="projects-title" className="mt-1 text-lg font-semibold text-foreground">Projects</h2>
        </div>
        <Button type="button" variant="brand" size="sm" onClick={() => setDialogOpen(true)}>
          <Plus aria-hidden="true" className="h-4 w-4" />
          Create project
        </Button>
      </div>

      {projects.length === 0 && !pendingName ? (
        <Card>
          <CardContent className="flex flex-col items-start gap-3 py-6 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <p className="font-medium text-foreground">No projects yet</p>
              <p className="mt-1 text-sm text-muted">Create a project to run its first site audit.</p>
            </div>
            <Button type="button" variant="secondary" size="sm" onClick={() => setDialogOpen(true)}>
              <Plus aria-hidden="true" className="h-4 w-4" />
              Add a domain
            </Button>
          </CardContent>
        </Card>
      ) : (
        <div className="space-y-3">
          {pendingName && (
            <Card aria-live="polite">
              <CardContent className="flex items-center gap-3 py-5">
                <LoaderCircle aria-hidden="true" className="h-5 w-5 animate-spin text-muted" />
                <span className="text-sm font-medium text-foreground">Running initial audit for {pendingName}…</span>
              </CardContent>
            </Card>
          )}
          {projects.map((project) => (
            <ProjectCard key={project.id} project={project} />
          ))}
        </div>
      )}

      {dialogOpen && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 p-4"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget) closeDialog();
          }}
        >
          <section role="dialog" aria-modal="true" aria-labelledby="create-project-title" className="w-full max-w-lg rounded-xl border border-border bg-background shadow-[0_2px_10px_rgba(0,0,0,0.12)]">
            <div className="flex items-start justify-between border-b border-border px-5 py-4">
              <div>
                <h2 id="create-project-title" className="text-base font-semibold text-foreground">Create project</h2>
                <p className="mt-1 text-sm text-muted">Add a domain and start its first audit.</p>
              </div>
              <button type="button" aria-label="Close dialog" onClick={closeDialog} disabled={submitting} className="rounded-md p-1.5 text-muted transition hover:bg-surface hover:text-foreground disabled:opacity-50">
                <X aria-hidden="true" className="h-4 w-4" />
              </button>
            </div>
            <form onSubmit={submit} noValidate className="space-y-4 p-5">
              <div className="space-y-1.5">
                <Label htmlFor="project-domain">Domain</Label>
                <Input id="project-domain" name="domain" placeholder="example.com" value={domain} disabled={submitting} aria-describedby={fieldError ? 'project-domain-error' : undefined} onChange={(event) => { setDomain(event.target.value); setFieldError(null); }} />
                {fieldError && <p id="project-domain-error" role="alert" className="text-sm text-danger">{fieldError}</p>}
              </div>
              <div className="space-y-1.5">
                <Label htmlFor="project-name">Project name</Label>
                <Input id="project-name" name="name" placeholder={domain ? hostFor(domain) : 'My website'} value={name} disabled={submitting} onChange={(event) => setName(event.target.value)} />
              </div>
              <div className="rounded-lg border border-border p-3">
                <label className="flex cursor-pointer items-center justify-between gap-3 text-sm font-medium text-foreground" htmlFor="project-competitors">
                  <span className="inline-flex items-center gap-2"><Globe2 aria-hidden="true" className="h-4 w-4 text-muted" />Track a competitor</span>
                  <input id="project-competitors" type="checkbox" checked={competitorsEnabled} disabled={submitting} onChange={(event) => setCompetitorsEnabled(event.target.checked)} className="h-4 w-4 accent-black" />
                </label>
                {competitorsEnabled && <Input aria-label="Competitor website" className="mt-3" placeholder="competitor.com" value={competitorUrl} disabled={submitting} onChange={(event) => setCompetitorUrl(event.target.value)} />}
              </div>
              <label htmlFor="project-share" className="flex cursor-pointer items-start gap-2 text-sm text-muted">
                <input id="project-share" type="checkbox" checked={shareWhenCreated} disabled={submitting} onChange={(event) => setShareWhenCreated(event.target.checked)} className="mt-0.5 h-4 w-4 accent-black" />
                <span>Share once created <span className="block text-xs">Saved as a project preference; workspace sharing is not connected yet.</span></span>
              </label>
              {submitError && <p role="alert" className="text-sm text-danger">{submitError}</p>}
              <div className="flex justify-end gap-2 border-t border-border pt-4">
                <Button type="button" variant="outline" onClick={closeDialog} disabled={submitting}>Cancel</Button>
                <Button type="submit" variant="brand" loading={submitting}>
                  {submitting ? 'Auditing…' : 'Create project'}
                  {!submitting && <ArrowUpRight aria-hidden="true" className="h-4 w-4" />}
                </Button>
              </div>
            </form>
          </section>
        </div>
      )}
    </section>
  );
}

function ProjectCard({ project }: { project: Project }): JSX.Element {
  const metrics = [
    { label: 'AI visibility', value: 'Unavailable', href: '/ai-visibility' },
    { label: 'Mentions', value: 'Unavailable', href: '/ai-visibility' },
    { label: 'Site health', value: `${project.siteHealth}/100`, href: `/audits/${project.auditId}`, action: 'Check website issues' },
    { label: 'Visibility', value: 'Unavailable', href: '/rank-checker', action: 'Track keyword positions' },
    { label: 'Organic traffic', value: 'Unavailable', href: '/rank-checker' },
    { label: 'Organic keywords', value: 'Unavailable', href: '/rank-checker' },
    { label: 'Backlinks', value: 'Unavailable', href: '/backlinks' },
  ];

  return (
    <Card>
      <CardContent className="p-0">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-border px-4 py-3.5">
          <div className="min-w-0">
            <p className="truncate text-sm font-semibold text-foreground">{project.name}</p>
            <p className="mt-0.5 truncate text-xs text-muted">{hostFor(project.url)}</p>
          </div>
          <Link to={`/audits/${project.auditId}`} className={buttonVariants({ variant: 'outline', size: 'sm' })}>
            Latest audit <ArrowUpRight aria-hidden="true" className="h-3.5 w-3.5" />
          </Link>
        </div>
        <div className="grid divide-y divide-border sm:grid-cols-2 sm:divide-y-0 lg:grid-cols-4 xl:grid-cols-7">
          {metrics.map((metric) => (
            <div key={metric.label} className="min-w-0 px-4 py-3 sm:border-b sm:border-border lg:border-b-0 lg:border-r lg:last:border-r-0">
              <div className="flex items-center gap-1 text-[0.68rem] font-medium text-muted">
                <span>{metric.label}</span>
                <span title="Current and previous monthly counts are unavailable from connected providers." aria-label="Monthly comparison unavailable" className="inline-flex"><CircleHelp aria-hidden="true" className="h-3 w-3" /></span>
              </div>
              <p className="mt-1 truncate text-sm font-semibold tabular-nums text-foreground">{metric.value}</p>
              {metric.action && <Link to={metric.href} className="mt-1 inline-flex items-center gap-1 text-[0.68rem] font-semibold text-primary hover:underline">{metric.action}<ChevronDown aria-hidden="true" className="h-3 w-3 -rotate-90" /></Link>}
              {!metric.action && <p className="mt-1 text-[0.68rem] text-muted">No provider data</p>}
            </div>
          ))}
        </div>
        <div className="flex items-center gap-1.5 border-t border-border px-4 py-2 text-xs text-muted">
          <Check aria-hidden="true" className="h-3.5 w-3.5" />
          Audited {new Date(project.checkedAt).toLocaleDateString()}
          {project.competitorUrl && <span className="ml-auto">Competitor: {hostFor(project.competitorUrl)}</span>}
        </div>
      </CardContent>
    </Card>
  );
}