import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import {
  ArrowLeft,
  ArrowRight,
  Check,
  CheckCircle2,
  Circle,
  Code2,
  FileSearch,
  Globe2,
  Image as ImageIcon,
  Link2,
  Loader2,
  ScanLine,
  ShieldCheck,
  Sparkles,
  Zap,
} from 'lucide-react';
import { api } from '../../services/api/endpoints';
import { ApiError, describeErrorCode, toApiError } from '../../services/api/errors';
import { AuthGatekeeperMeter, useAuthGatekeeper } from '../../components/gate/AuthGatekeeper';
import { validateAuditUrl } from '../../utils/validation';
import { PageHeader } from '../../components/layout/PageHeader';
import { Alert } from '../../components/ui/alert';
import { Badge } from '../../components/ui/badge';
import { Button, buttonVariants } from '../../components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '../../components/ui/card';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { Progress } from '../../components/ui/progress';
import { cn } from '../../utils/utils';

const CRAWL_STEPS = [
  { at: 6, label: 'Resolve URL and apply safety policy', detail: 'Final URL, redirects and public-host checks.' },
  { at: 22, label: 'Fetch static HTML over HTTP', detail: 'Response status, headers, page size and timing.' },
  { at: 44, label: 'Parse metadata and content', detail: 'Title, meta description, headings, copy and canonical.' },
  { at: 64, label: 'Inspect links and images', detail: 'Internal, external, broken links and alt coverage.' },
  { at: 82, label: 'Score findings and build fix guides', detail: 'Errors, warnings, notices and category weights.' },
  { at: 96, label: 'Finalise the report', detail: 'Persist the report and open your dashboard.' },
];

const CHECKS = [
  { icon: ScanLine, label: 'On-page SEO', detail: 'Title, meta description, H1–H6, canonical, robots and content depth.' },
  { icon: Link2, label: 'Internal links', detail: 'Internal/external counts and broken-link checks.' },
  { icon: ImageIcon, label: 'Images', detail: 'Alt coverage and image-related metadata.' },
  { icon: Code2, label: 'Markup', detail: 'Structured data, social tags and crawl directives.' },
  { icon: ShieldCheck, label: 'Technical signals', detail: 'HTTP status, redirects, page size and response time.' },
];

type AuditRun = { status: 'idle' } | { status: 'running' } | { status: 'error'; error: ApiError };

export function NewAuditPage(): JSX.Element {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const { gate } = useAuthGatekeeper();
  const [url, setUrl] = useState('');
  const [fieldError, setFieldError] = useState<string | null>(null);
  const [run, setRun] = useState<AuditRun>({ status: 'idle' });
  const [progress, setProgress] = useState(0);
  const timerRef = useRef<number | null>(null);
  const initialProcessed = useRef(false);
  const mountedRef = useRef(true);

  const submitting = run.status === 'running';

  const stopTimer = useCallback(() => {
    if (timerRef.current !== null) {
      window.clearInterval(timerRef.current);
      timerRef.current = null;
    }
  }, []);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      stopTimer();
    };
  }, [stopTimer]);

  const runAudit = useCallback(
    async (target: string) => {
      const validationMessage = validateAuditUrl(target);
      setFieldError(validationMessage);
      setRun({ status: 'idle' });
      setProgress(0);
      if (validationMessage) return;

      const allowed = await gate(async () => {
        setRun({ status: 'running' });
        setProgress(4);
        stopTimer();
        timerRef.current = window.setInterval(() => {
          setProgress((current) => {
            if (current >= 94) return current;
            const increment = current < 40 ? 3 : current < 70 ? 2 : 1;
            return Math.min(94, current + increment);
          });
        }, 650);

        try {
          const report = await api.createAudit({ url: target.trim() });
          stopTimer();
          setProgress(100);
          if (mountedRef.current) {
            navigate(`/audits/${report.id}`);
          }
        } catch (error) {
          stopTimer();
          setProgress(0);
          if (mountedRef.current) {
            setRun({ status: 'error', error: toApiError(error) });
          }
        }
      });
      if (!allowed) {
        stopTimer();
        setRun({ status: 'idle' });
        setProgress(0);
      }
    },
    [gate, navigate, stopTimer],
  );

  useEffect(() => {
    if (initialProcessed.current) return;
    initialProcessed.current = true;
    const sharedUrl = searchParams.get('url');
    if (!sharedUrl) return;
    setUrl(sharedUrl);
    if (searchParams.get('run') === '1') {
      void runAudit(sharedUrl);
    }
  }, [runAudit, searchParams]);

  const onSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    await runAudit(url);
  };

  const currentStep = CRAWL_STEPS.reduce((index, step, stepIndex) => (progress >= step.at ? stepIndex : index), 0);
  const targetHost = (() => {
    try {
      return new URL(url.trim()).host;
    } catch {
      return url.trim() || 'your site';
    }
  })();

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Site Audit"
        title="Run a site audit"
        description="Analyse a public page's technical foundation and turn every finding into a prioritised fix."
        actions={
          <Link to="/audits" className={buttonVariants({ variant: 'secondary', size: 'sm' })}>
            <ArrowLeft aria-hidden="true" className="h-4 w-4" />
            All audits
          </Link>
        }
      />

      <section className="glass-card relative overflow-hidden rounded-3xl p-5 sm:p-7">
        <div className="pointer-events-none absolute inset-0 bg-hero-mesh opacity-30 dark:opacity-60" aria-hidden="true" />
        <div
          className="pointer-events-none absolute -right-24 -top-28 h-72 w-72 rounded-full bg-brand-gradient opacity-20 blur-3xl"
          aria-hidden="true"
        />
        <div className="relative">
          <span className="inline-flex items-center gap-2 rounded-full border border-border bg-surface px-3 py-1.5 text-[0.68rem] font-semibold uppercase tracking-[0.16em] text-muted">
            <Sparkles aria-hidden="true" className="h-3.5 w-3.5 text-primary" />
            Live static-HTML crawl
          </span>
          <h2 className="mt-4 max-w-3xl text-balance text-xl font-bold tracking-tight text-foreground sm:text-2xl lg:text-[1.7rem]">
            Point SiteLens at any public page.{' '}
            <span className="text-gradient-brand">Get the fix list, not a guess.</span>
          </h2>
          <p className="mt-2 max-w-2xl text-sm leading-relaxed text-muted">
            SiteLens fetches the page over HTTP and analyses the static HTML. Client-side JavaScript and
            browser-rendered DOM checks are reported as not performed.
          </p>

          <form onSubmit={onSubmit} noValidate className="mt-6">
            <Label htmlFor="audit-url" className="text-[0.68rem] font-semibold uppercase tracking-[0.16em] text-muted">
              Page URL
            </Label>
            <div className="mt-2 flex flex-col gap-2 rounded-2xl border border-border/80 bg-surface/60 p-2 shadow-[0_0_30px_-18px_var(--primary)] backdrop-blur-xl transition-all duration-200 ease-spring focus-within:border-primary/60 focus-within:shadow-glow sm:flex-row sm:items-center">
              <div className="relative flex-1">
                <Globe2
                  aria-hidden="true"
                  className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-primary"
                />
                <Input
                  id="audit-url"
                  name="url"
                  type="url"
                  inputMode="url"
                  autoComplete="url"
                  placeholder="https://example.com/page"
                  className="h-12 border-0 bg-transparent pl-10 text-base shadow-none hover:border-0 focus-visible:ring-0"
                  value={url}
                  invalid={fieldError !== null}
                  aria-describedby={fieldError ? 'audit-url-error' : undefined}
                  disabled={submitting}
                  onChange={(event) => {
                    setUrl(event.target.value);
                    if (fieldError) setFieldError(null);
                  }}
                />
              </div>
              <Button
                type="submit"
                variant="brand"
                size="lg"
                loading={submitting}
                className="h-12 shrink-0 rounded-xl px-6"
              >
                {submitting ? 'Auditing…' : 'Run audit'}
                {!submitting && <ArrowRight aria-hidden="true" className="h-4 w-4" />}
              </Button>
            </div>
            {fieldError && (
              <p id="audit-url-error" role="alert" className="mt-2 px-1 text-sm font-medium text-danger">
                {fieldError}
              </p>
            )}

            <div className="mt-3 flex flex-wrap items-center gap-x-5 gap-y-2 px-1 text-xs text-muted">
              <span className="inline-flex items-center gap-1.5">
                <CheckCircle2 aria-hidden="true" className="h-3.5 w-3.5 text-success" />
                Live HTML analysis
              </span>
              <span className="inline-flex items-center gap-1.5">
                <ShieldCheck aria-hidden="true" className="h-3.5 w-3.5 text-primary" />
                Evidence-backed findings
              </span>
              <span className="inline-flex items-center gap-1.5">
                <Zap aria-hidden="true" className="h-3.5 w-3.5 text-primary" />
                Instant score
              </span>
            </div>

            <AuthGatekeeperMeter className="mt-3" />

            {run.status === 'error' && (
              <Alert
                variant="danger"
                title={describeErrorCode(run.error.code) ?? 'Audit failed'}
                className="mt-4"
              >
                <p>{run.error.message}</p>
                <p className="mt-1 flex flex-wrap items-center gap-2">
                  <Badge variant="danger">{run.error.code}</Badge>
                  <span className="text-xs">HTTP {run.error.status || '—'}</span>
                </p>
              </Alert>
            )}
          </form>
        </div>
      </section>

      {(submitting || progress > 0) && (
        <Card className="overflow-hidden border-primary">
          <div className="h-1 w-full bg-surface">
            <div className="h-full bg-brand-gradient transition-all duration-500" style={{ width: `${progress}%` }} />
          </div>
          <CardHeader className="flex-row items-center justify-between gap-3">
            <div>
              <CardTitle className="flex items-center gap-2">
                <Loader2 aria-hidden="true" className="h-4 w-4 animate-spin text-primary" />
                Auditing {targetHost}
              </CardTitle>
              <p className="mt-0.5 text-xs text-muted">Live analysis sequence · {Math.round(progress)}% complete</p>
            </div>
            <Badge variant="primary">Running</Badge>
          </CardHeader>
          <CardContent className="space-y-4">
            <Progress value={progress} label="Audit progress" />
            <ol className="grid gap-3 sm:grid-cols-2">
              {CRAWL_STEPS.map((step, index) => {
                const done = progress >= step.at && index < currentStep;
                const active = index === currentStep && progress < 96;
                return (
                  <li key={step.label} className="flex items-start gap-3 rounded-xl border border-border bg-surface p-3">
                    <span
                      className={cn(
                        'mt-0.5 flex h-6 w-6 shrink-0 items-center justify-center rounded-full',
                        done
                          ? 'bg-success-bg text-success'
                          : active
                            ? 'bg-primary-bg text-primary'
                            : 'bg-card text-muted',
                      )}
                    >
                      {done ? (
                        <CheckCircle2 aria-hidden="true" className="h-4 w-4" />
                      ) : active ? (
                        <Loader2 aria-hidden="true" className="h-3.5 w-3.5 animate-spin" />
                      ) : (
                        <Circle aria-hidden="true" className="h-3.5 w-3.5" />
                      )}
                    </span>
                    <span className="min-w-0">
                      <span className={cn('block text-sm font-medium', done || active ? 'text-foreground' : 'text-muted')}>
                        {step.label}
                      </span>
                      <span className="block text-xs text-muted">{step.detail}</span>
                    </span>
                  </li>
                );
              })}
            </ol>
            <p className="rounded-xl border border-border bg-surface px-3 py-2 text-xs leading-relaxed text-muted">
              Progress is an estimate while the live request runs. The report appears as soon as the backend
              finishes; no findings are shown before they are measured.
            </p>
          </CardContent>
        </Card>
      )}

      <div className="grid gap-5 xl:grid-cols-[1.15fr_0.85fr]">
        <section aria-labelledby="checks-heading">
          <div className="mb-3 flex items-center justify-between gap-3">
            <div className="flex items-center gap-2">
              <span className="flex h-8 w-8 items-center justify-center rounded-xl bg-primary-bg text-primary">
                <FileSearch aria-hidden="true" className="h-4 w-4" />
              </span>
              <div>
                <h2 id="checks-heading" className="text-sm font-semibold text-foreground">
                  What gets checked
                </h2>
                <p className="text-xs text-muted">Five evidence-backed categories.</p>
              </div>
            </div>
            <Badge variant="primary">5 checks</Badge>
          </div>
          <div className="grid gap-3">
            {CHECKS.map((check) => (
              <div key={check.label} className="glass-card hover-lift rounded-2xl p-4">
                <div className="flex items-start gap-3">
                  <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl border border-primary bg-primary-bg text-primary">
                    <check.icon aria-hidden="true" className="h-4 w-4" />
                  </span>
                  <div className="min-w-0 flex-1">
                    <div className="flex items-start justify-between gap-2">
                      <p className="text-sm font-semibold text-foreground">{check.label}</p>
                      <span className="flex h-5 w-5 shrink-0 items-center justify-center rounded-full bg-success-bg text-success">
                        <Check aria-hidden="true" className="h-3 w-3" />
                        <span className="sr-only">Checked</span>
                      </span>
                    </div>
                    <p className="mt-1 text-xs leading-relaxed text-muted">{check.detail}</p>
                  </div>
                </div>
              </div>
            ))}
          </div>
        </section>

        <div className="space-y-5">
          <Card className="overflow-hidden">
            <CardHeader className="flex-row items-center justify-between gap-3">
              <div>
                <CardTitle className="flex items-center gap-2">
                  <CheckCircle2 aria-hidden="true" className="h-4 w-4 text-success" />
                  What you get back
                </CardTitle>
                <p className="mt-0.5 text-xs text-muted">Every result is tied to the evidence that produced it.</p>
              </div>
              <Badge variant="success">Measured</Badge>
            </CardHeader>
            <CardContent className="space-y-3">
              {[
                ['Health score', 'Weighted across crawlability, metadata, links and markup.'],
                ['Prioritised findings', 'Errors, warnings and notices with affected URLs.'],
                ['Fix guidance', 'Plain-English remediation beside every issue.'],
              ].map(([title, detail]) => (
                <div key={title} className="flex items-start gap-3 rounded-xl border border-border bg-surface p-3.5">
                  <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-success-bg text-success">
                    <CheckCircle2 aria-hidden="true" className="h-4 w-4" />
                  </span>
                  <span className="min-w-0">
                    <span className="block text-sm font-semibold text-foreground">{title}</span>
                    <span className="mt-0.5 block text-xs leading-relaxed text-muted">{detail}</span>
                  </span>
                </div>
              ))}
            </CardContent>
          </Card>

          <section className="glass-card relative overflow-hidden rounded-2xl p-5">
            <div className="absolute inset-x-0 top-0 h-1 bg-brand-gradient" aria-hidden="true" />
            <div
              className="pointer-events-none absolute -right-16 -top-20 h-48 w-48 rounded-full bg-brand-gradient opacity-15 blur-3xl"
              aria-hidden="true"
            />
            <div className="relative">
              <div className="flex items-center gap-2">
                <span className="flex h-8 w-8 items-center justify-center rounded-xl bg-primary-bg text-primary">
                  <ShieldCheck aria-hidden="true" className="h-4 w-4" />
                </span>
                <p className="text-[0.65rem] font-bold uppercase tracking-[0.18em] text-primary">Scope note</p>
              </div>
              <h2 className="mt-3 text-base font-bold text-foreground">Single-page, evidence-first analysis</h2>
              <p className="mt-2 text-sm leading-relaxed text-muted">
                Each run audits one page. Link targets and image references are inspected from that page; a full
                multi-page deep crawl is not performed by this build.
              </p>
              <ul className="mt-3 space-y-1.5 text-xs text-muted">
                {['Static HTML fetched over HTTP', 'JavaScript-rendered DOM is not executed', 'No finding appears before it is measured'].map(
                  (item) => (
                    <li key={item} className="flex items-center gap-2">
                      <span className="h-1.5 w-1.5 shrink-0 rounded-full bg-success" aria-hidden="true" />
                      {item}
                    </li>
                  ),
                )}
              </ul>
              <Link
                to="/audits"
                className="mt-4 inline-flex items-center gap-1.5 text-xs font-semibold text-primary hover:underline"
              >
                See previous reports
                <ArrowRight aria-hidden="true" className="h-3.5 w-3.5" />
              </Link>
            </div>
          </section>
        </div>
      </div>
    </div>
  );
}
