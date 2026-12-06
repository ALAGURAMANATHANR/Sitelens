import { useState, type FormEvent } from 'react';
import {
  CheckCircle2,
  Code2,
  FileWarning,
  Info,
  Search,
  ShieldAlert,
  ShieldCheck,
  ShieldX,
} from 'lucide-react';
import { api } from '../../services/api/endpoints';
import { ApiError, toApiError } from '../../services/api/errors';
import { validateAuditUrl } from '../../utils/validation';
import { PageHeader } from '../../components/layout/PageHeader';
import { CopyButton } from '../../components/common/CopyButton';
import { MetricTile } from '../../components/common/MetricTile';
import { ScoreRing } from '../../components/common/ScoreRing';
import { Badge, type BadgeVariant } from '../../components/ui/badge';
import { Button } from '../../components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '../../components/ui/card';
import { ErrorState } from '../../components/ui/error-state';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { Skeleton } from '../../components/ui/skeleton';
import { formatDateTime } from '../../utils/format';
import type {
  SecurityFinding,
  SecurityHeaderCheck,
  SecurityScanResponse,
  SecuritySeverity,
} from '../../types/api';
import { cn } from '../../utils/utils';

type ResultState =
  | { status: 'idle' }
  | { status: 'loading' }
  | { status: 'success'; data: SecurityScanResponse }
  | { status: 'error'; error: ApiError };

const SEVERITY_TONE: Record<SecuritySeverity, BadgeVariant> = {
  critical: 'danger',
  high: 'danger',
  medium: 'warning',
  low: 'info',
  info: 'neutral',
};

const SEVERITY_ORDER: Record<SecuritySeverity, number> = {
  critical: 0,
  high: 1,
  medium: 2,
  low: 3,
  info: 4,
};

const STATUS_TONE: Record<SecurityHeaderCheck['status'], BadgeVariant> = {
  present: 'success',
  weak: 'warning',
  missing: 'danger',
  'not-applicable': 'neutral',
};

const STATUS_LABEL: Record<SecurityHeaderCheck['status'], string> = {
  present: 'Present',
  weak: 'Weak',
  missing: 'Missing',
  'not-applicable': 'Not applicable',
};

function severityLabel(severity: SecuritySeverity): string {
  return severity.charAt(0).toUpperCase() + severity.slice(1);
}

function findingOrder(finding: SecurityFinding): number {
  return SEVERITY_ORDER[finding.severity] ?? 5;
}

function CodeBlock({ code, label }: { code: string; label: string }): JSX.Element {
  return (
    <div className="relative overflow-hidden rounded-2xl border border-border/80 bg-background shadow-card">
      <div className="flex items-center justify-between gap-2 border-b border-border bg-surface/80 px-3 py-2">
        <span className="inline-flex items-center gap-1.5 text-[0.65rem] font-semibold uppercase tracking-[0.16em] text-sidebar-muted">
          <Code2 className="h-3.5 w-3.5 text-primary" aria-hidden="true" />
          Suggested code
        </span>
        <CopyButton value={code} label={label} className="text-sidebar-muted hover:bg-surface-elevated hover:text-foreground" />
      </div>
      <pre className="overflow-x-auto p-3 text-xs leading-5 text-sidebar-text">
        <code>{code}</code>
      </pre>
    </div>
  );
}

export function SecuritySemgrepPage(): JSX.Element {
  const [url, setUrl] = useState('');
  const [fieldError, setFieldError] = useState<string | null>(null);
  const [result, setResult] = useState<ResultState>({ status: 'idle' });

  const onSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const validationMessage = validateAuditUrl(url);
    setFieldError(validationMessage);
    if (validationMessage) return;
    await runScan(url.trim());
  };

  const runScan = async (target: string) => {
    setResult({ status: 'loading' });
    try {
      const data = await api.securityScan({ url: target });
      setResult({ status: 'success', data });
    } catch (error) {
      setResult({ status: 'error', error: toApiError(error) });
    }
  };

  const data = result.status === 'success' ? result.data : null;
  const owaspGroups = data
    ? Object.entries(
        data.findings.reduce<Record<string, SecurityFinding[]>>((groups, finding) => {
          const key = finding.owasp || 'Uncategorised risk';
          groups[key] = [...(groups[key] ?? []), finding];
          return groups;
        }, {}),
      ).sort(([, left], [, right]) => {
        const leftOrder = Math.min(...left.map(findingOrder));
        const rightOrder = Math.min(...right.map(findingOrder));
        return leftOrder - rightOrder;
      })
    : [];
  const codeFindings = data
    ? [...data.findings].sort((left, right) => findingOrder(left) - findingOrder(right)).slice(0, 12)
    : [];

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Security"
        title="Semgrep-style security posture"
        description="Inspect response hardening, OWASP risk exposure and code-level remediation from the fetched page and headers. The rules are deterministic and evidence-backed; no source repository or attack payload is used."
        actions={
          <Badge variant="outline" className="h-8 px-3">
            <ShieldCheck className="h-3.5 w-3.5 text-success" aria-hidden="true" />
            Static evidence, not a penetration test
          </Badge>
        }
      />

      <Card>
        <CardHeader>
          <CardTitle>Scan a page</CardTitle>
          <CardDescription>
            The page is fetched once and evaluated against security-header rules plus HTML
            hardening patterns. JavaScript, source repositories, dependencies and authenticated areas
            are outside this scan.
          </CardDescription>
        </CardHeader>
        <CardContent>
          <form onSubmit={onSubmit} noValidate className="space-y-4">
            <div>
              <Label htmlFor="security-url">Page URL</Label>
              <div className="flex flex-col gap-2 sm:flex-row">
                <div className="relative flex-1">
                  <Search
                    aria-hidden="true"
                    className="pointer-events-none absolute left-2.5 top-1/2 h-4 w-4 -translate-y-1/2 text-muted"
                  />
                  <Input
                    id="security-url"
                    name="url"
                    placeholder="https://example.com"
                    className="pl-8"
                    value={url}
                    invalid={fieldError !== null}
                    aria-describedby={fieldError ? 'security-url-error' : undefined}
                    onChange={(event) => {
                      setUrl(event.target.value);
                      if (fieldError) setFieldError(null);
                    }}
                  />
                </div>
                <Button type="submit" variant="brand" loading={result.status === 'loading'} className="h-10">
                  {result.status === 'loading' ? 'Scanning headers…' : 'Run security scan'}
                </Button>
              </div>
              {fieldError && (
                <p id="security-url-error" role="alert" className="mt-1.5 text-sm text-danger">
                  {fieldError}
                </p>
              )}
            </div>
            <p className="flex items-start gap-2 rounded-xl border border-border bg-surface/60 p-3 text-xs leading-5 text-muted">
              <Info className="mt-0.5 h-3.5 w-3.5 shrink-0 text-primary" aria-hidden="true" />
              Semgrep-style rules are evaluated locally in Java. Findings are hardening opportunities,
              not proof that an application is exploitable.
            </p>
          </form>
        </CardContent>
      </Card>

      {result.status === 'loading' && (
        <div className="space-y-6">
          <Skeleton className="h-56 w-full rounded-2xl" />
          <div className="grid gap-4 xl:grid-cols-2">
            <Skeleton className="h-96 w-full rounded-2xl" />
            <Skeleton className="h-96 w-full rounded-2xl" />
          </div>
        </div>
      )}

      {result.status === 'error' && (
        <ErrorState error={result.error} onRetry={() => void runScan(url.trim())} />
      )}

      {data && (
        <>
          <Card className="overflow-hidden">
            <div className="h-1 w-full bg-primary" aria-hidden="true" />
            <CardContent className="grid gap-6 lg:grid-cols-[14rem_minmax(0,1fr)]">
              <div className="flex flex-col items-center justify-center gap-2 rounded-2xl border border-border bg-surface p-6">
                <ScoreRing score={data.score} size={150} label="Security score" />
                <div className="flex items-center gap-2">
                  <Badge variant={data.score >= 80 ? 'success' : data.score >= 60 ? 'warning' : 'danger'}>
                    Grade {data.grade}
                  </Badge>
                  <span className="text-xs text-muted">headers + HTML</span>
                </div>
                <p className="text-center text-xs leading-5 text-muted">
                  A low score identifies missing hardening, not a confirmed breach.
                </p>
              </div>

              <div className="min-w-0 space-y-4">
                <div className="flex flex-wrap items-center gap-2">
                  <Badge variant="primary">{data.engine.name}</Badge>
                  <Badge variant="outline">{data.engine.rulesEvaluated} rules evaluated</Badge>
                  <span className="text-xs text-muted">Checked {formatDateTime(data.checkedAt)}</span>
                </div>
                <p className="break-all text-sm text-muted">
                  <span className="font-medium text-foreground">Final URL:</span> {data.finalUrl}
                </p>
                <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
                  <MetricTile label="Critical" value={data.summary.critical} tone="danger" />
                  <MetricTile label="High" value={data.summary.high} tone="danger" />
                  <MetricTile label="Medium" value={data.summary.medium} tone="warning" />
                  <MetricTile label="Passed checks" value={data.summary.passed} tone="success" />
                </div>
                <p className="text-xs leading-5 text-muted">{data.engine.description}</p>
              </div>
            </CardContent>
          </Card>

          <div className="grid gap-6 xl:grid-cols-[minmax(0,1.15fr)_minmax(0,0.85fr)]">
            <Card>
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <ShieldAlert className="h-4 w-4 text-primary" aria-hidden="true" />
                  Security header matrix
                </CardTitle>
                <CardDescription>
                  Observed response headers against the recommended baseline. Not-applicable checks
                  do not reduce the score.
                </CardDescription>
              </CardHeader>
              <CardContent className="space-y-3">
                {data.headers.map((header) => (
                  <details
                    key={header.key}
                    className="group rounded-xl border border-border bg-card p-3 open:bg-surface/40"
                  >
                    <summary className="flex cursor-pointer list-none flex-wrap items-center justify-between gap-2">
                      <span className="flex min-w-0 items-center gap-2">
                        {header.status === 'present' ? (
                          <CheckCircle2 className="h-4 w-4 shrink-0 text-success" aria-hidden="true" />
                        ) : header.status === 'missing' || header.status === 'weak' ? (
                          <ShieldX className="h-4 w-4 shrink-0 text-danger" aria-hidden="true" />
                        ) : (
                          <Info className="h-4 w-4 shrink-0 text-muted" aria-hidden="true" />
                        )}
                        <span className="truncate text-sm font-medium text-foreground">{header.label}</span>
                      </span>
                      <span className="flex items-center gap-2">
                        <Badge variant={SEVERITY_TONE[header.severity]}>{severityLabel(header.severity)}</Badge>
                        <Badge variant={STATUS_TONE[header.status]}>{STATUS_LABEL[header.status]}</Badge>
                      </span>
                    </summary>
                    <div className="mt-3 space-y-3 border-t border-border pt-3 text-xs leading-5 text-muted">
                      <p>
                        <span className="font-medium text-foreground">Observed:</span>{' '}
                        <span className="break-all font-mono">{header.value ?? 'Not sent'}</span>
                      </p>
                      <p>
                        <span className="font-medium text-foreground">Expected:</span> {header.expected}
                      </p>
                      <p>
                        <span className="font-medium text-foreground">Why it matters:</span> {header.why}
                      </p>
                      <p>
                        <span className="font-medium text-foreground">OWASP:</span> {header.owasp}
                      </p>
                      <p>
                        <span className="font-medium text-foreground">Recommendation:</span>{' '}
                        {header.recommendation}
                      </p>
                      {header.status !== 'present' && header.status !== 'not-applicable' && (
                        <CodeBlock code={header.snippet} label={`Copy ${header.label} fix`} />
                      )}
                    </div>
                  </details>
                ))}
              </CardContent>
            </Card>

            <Card>
              <CardHeader>
                <CardTitle className="flex items-center gap-2">
                  <FileWarning className="h-4 w-4 text-primary" aria-hidden="true" />
                  OWASP risk map
                </CardTitle>
                <CardDescription>
                  Findings grouped by OWASP Top 10 category. Counts describe observed page evidence,
                  not exploit attempts.
                </CardDescription>
              </CardHeader>
              <CardContent className="space-y-3">
                {owaspGroups.length === 0 ? (
                  <div className="rounded-xl border border-success/30 bg-success-bg p-4 text-sm text-success">
                    No static findings were confirmed for this page.
                  </div>
                ) : (
                  owaspGroups.map(([category, findings]) => (
                    <div key={category} className="rounded-xl border border-border bg-surface/50 p-3">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <p className="text-sm font-semibold text-foreground">{category}</p>
                        <Badge variant={SEVERITY_TONE[findings[0].severity]}>
                          {findings.length} finding{findings.length === 1 ? '' : 's'}
                        </Badge>
                      </div>
                      <ul className="mt-2 space-y-1.5">
                        {findings.map((finding) => (
                          <li key={finding.ruleId} className="flex items-start gap-2 text-xs text-muted">
                            <span
                              className={cn(
                                'mt-1 h-1.5 w-1.5 shrink-0 rounded-full',
                                finding.severity === 'critical' || finding.severity === 'high'
                                  ? 'bg-danger'
                                  : finding.severity === 'medium'
                                    ? 'bg-warning'
                                    : 'bg-info',
                              )}
                              aria-hidden="true"
                            />
                            <span>
                              <span className="font-medium text-foreground">{finding.title}</span>
                              <span className="text-muted"> · {severityLabel(finding.severity)}</span>
                            </span>
                          </li>
                        ))}
                      </ul>
                    </div>
                  ))
                )}

                <div className="rounded-xl border border-border bg-card p-3 text-xs leading-5 text-muted">
                  <p className="font-medium text-foreground">What this means</p>
                  <p className="mt-1">
                    A finding is a confirmed pattern in fetched HTML or headers. Remediation snippets
                    show one safe starting point; validate them against your framework and deployment.
                  </p>
                </div>
              </CardContent>
            </Card>
          </div>

          <Card>
            <CardHeader>
              <CardTitle className="flex items-center gap-2">
                <Code2 className="h-4 w-4 text-primary" aria-hidden="true" />
                Code recommendations
              </CardTitle>
              <CardDescription>
                Prioritised fixes with copyable examples. Findings are ordered by severity; code is
                illustrative and must be adapted to the application.
              </CardDescription>
            </CardHeader>
            <CardContent className="space-y-4">
              {codeFindings.length === 0 ? (
                <p className="text-sm text-muted">
                  No remediation snippets are needed for the confirmed findings on this page.
                </p>
              ) : (
                codeFindings.map((finding) => (
                  <div key={finding.ruleId} className="rounded-2xl border border-border bg-card p-4">
                    <div className="flex flex-wrap items-start justify-between gap-2">
                      <div className="min-w-0">
                        <p className="text-sm font-semibold text-foreground">{finding.title}</p>
                        <p className="mt-0.5 font-mono text-[0.68rem] text-muted">{finding.ruleId}</p>
                      </div>
                      <div className="flex flex-wrap gap-2">
                        <Badge variant={SEVERITY_TONE[finding.severity]}>
                          {severityLabel(finding.severity)}
                        </Badge>
                        <Badge variant="outline">{finding.category}</Badge>
                      </div>
                    </div>
                    <p className="mt-3 break-words text-xs leading-5 text-muted">
                      <span className="font-medium text-foreground">Evidence:</span> {finding.evidence}
                    </p>
                    <p className="mt-2 text-sm leading-6 text-muted">{finding.recommendation}</p>
                    <div className="mt-3">
                      <CodeBlock code={finding.snippet} label={`Copy ${finding.title} fix`} />
                    </div>
                  </div>
                ))
              )}
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>Scope and limitations</CardTitle>
            </CardHeader>
            <CardContent>
              <ul className="space-y-2 text-sm leading-6 text-muted">
                {data.limitations.map((limitation) => (
                  <li key={limitation} className="flex gap-2">
                    <span className="mt-2 h-1 w-1 shrink-0 rounded-full bg-primary" aria-hidden="true" />
                    {limitation}
                  </li>
                ))}
              </ul>
            </CardContent>
          </Card>
        </>
      )}
    </div>
  );
}
