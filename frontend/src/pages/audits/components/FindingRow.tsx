import { ChevronDown, Lightbulb } from 'lucide-react';
import type { AuditFinding } from '../../../types/api';
import { Badge, type BadgeVariant } from '../../../components/ui/badge';
import { PriorityBadge, priorityOf } from '../../../components/common/SeverityBadge';
import { cn } from '../../../utils/utils';

export interface FindingImpact {
  label: string;
  description: string;
  variant: BadgeVariant;
}

export interface FindingRowProps {
  finding: AuditFinding;
  categoryLabel: string;
  healthImpact: FindingImpact;
  /** Group-local key so the same finding can be rendered in both group views without duplicate DOM ids. */
  scope: string;
  expanded: boolean;
  onToggle: () => void;
}

const REQUIRES_LABELS: Record<AuditFinding['requires'], string | null> = {
  none: null,
  rendering: 'Requires browser rendering',
  'external-service': 'Requires an external service',
};

const SOURCE_LABELS: Record<AuditFinding['source'], string> = {
  'static-html': 'Static HTML',
  http: 'HTTP response',
  pagespeed: 'PageSpeed Insights',
};

const PRIORITY_FALLBACK: Record<string, string> = {
  error: 'This issue can directly hurt indexing, rankings or user experience and should be fixed first.',
  warning: 'This issue has a medium impact and should be addressed after the errors are resolved.',
  notice: 'This is an informational observation. It does not reduce the core health score.',
  passed: 'No action is required for this check.',
  unavailable: 'This check was not performed, so its result is unverified rather than passed.',
};

/** Inline issue accordion. Expanding a row reveals evidence and its remediation guide without leaving the report. */
export function FindingRow({
  finding,
  categoryLabel,
  healthImpact,
  scope,
  expanded,
  onToggle,
}: FindingRowProps): JSX.Element {
  const priority = priorityOf(finding);
  const isUnavailable = finding.severity === 'unavailable';
  const requiresLabel = REQUIRES_LABELS[finding.requires];
  const affected = finding.affected ?? [];
  const buttonId = `finding-toggle-${scope}-${finding.id}`;
  const detailId = `finding-detail-${scope}-${finding.id}`;
  const affectedLabel = affected.length === 1 ? '1 captured reference' : `${affected.length} captured references`;
  const recommendation =
    finding.recommendation ??
    (priority === 'passed'
      ? 'No change is needed. Keep this check passing.'
      : priority === 'unavailable'
        ? 'Configure the required backend provider, then re-run the audit.'
        : 'Review the affected elements and apply the expected value shown below.');

  return (
    <li
      className={cn(
        'overflow-hidden rounded-xl border border-border/80 bg-surface/35 transition-all duration-200 ease-spring hover:border-primary/50 hover:bg-surface/50',
        isUnavailable && 'border-dashed',
      )}
    >
      <button
        id={buttonId}
        type="button"
        onClick={onToggle}
        aria-expanded={expanded}
        aria-controls={detailId}
        className="flex w-full items-start gap-3 p-3.5 text-left focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-[var(--ring)]"
      >
        <span className="mt-0.5 flex min-w-0 flex-1 flex-col gap-1.5">
          <span className="flex flex-wrap items-center gap-2">
            <span className="text-sm font-semibold text-foreground">{finding.label}</span>
            <PriorityBadge priority={priority} />
            <Badge variant="outline">{categoryLabel}</Badge>
            {affected.length > 0 && <Badge variant="neutral">{affected.length} affected</Badge>}
            {requiresLabel && <Badge variant="neutral">{requiresLabel}</Badge>}
          </span>
          <span className="block text-xs leading-relaxed text-muted">{finding.message}</span>
        </span>
        <ChevronDown
          aria-hidden="true"
          className={cn(
            'mt-0.5 h-4 w-4 shrink-0 text-muted transition-transform',
            expanded && 'rotate-180',
          )}
        />
      </button>

      {expanded && (
        <div
          id={detailId}
          role="region"
          aria-labelledby={buttonId}
          className="border-t border-border bg-surface"
        >
          <div className="grid gap-3 p-3.5 sm:grid-cols-3">
            <div className="rounded-lg border border-border bg-card p-3">
              <p className="text-[0.62rem] font-bold uppercase tracking-[0.16em] text-muted">Severity</p>
              <div className="mt-1.5 flex flex-wrap items-center gap-2">
                <PriorityBadge priority={priority} />
                <span className="text-xs text-muted">{finding.severity}</span>
              </div>
            </div>
            <div className="rounded-lg border border-border bg-card p-3">
              <p className="text-[0.62rem] font-bold uppercase tracking-[0.16em] text-muted">
                Affected URLs / elements
              </p>
              <p className="mt-1.5 text-sm font-semibold tabular-nums text-foreground">{affectedLabel}</p>
            </div>
            <div className="rounded-lg border border-border bg-card p-3">
              <p className="text-[0.62rem] font-bold uppercase tracking-[0.16em] text-muted">Health impact</p>
              <div className="mt-1.5">
                <Badge variant={healthImpact.variant} title={healthImpact.description}>
                  {healthImpact.label}
                </Badge>
              </div>
              <p className="mt-1 text-[0.68rem] leading-relaxed text-muted">{healthImpact.description}</p>
            </div>
          </div>

          <div className="px-3.5 pb-3.5">
            <p className="text-[0.62rem] font-bold uppercase tracking-[0.16em] text-muted">Why this matters</p>
            <p className="mt-1 text-sm leading-relaxed text-foreground">
              {finding.why ?? PRIORITY_FALLBACK[priority]}
            </p>
          </div>

          <div className="px-3.5 pb-3.5">
            <p className="text-[0.62rem] font-bold uppercase tracking-[0.16em] text-muted">Affected URLs / elements</p>
            {affected.length === 0 ? (
              <p className="mt-1 text-sm text-muted">
                No specific URL or element was captured for this check.
                {finding.actual ? ` Observed value: ${finding.actual}.` : ''}
              </p>
            ) : (
              <ul className="mt-2 max-h-56 space-y-1.5 overflow-y-auto pr-1">
                {affected.map((item, index) => (
                  <li
                    key={`${item}-${index}`}
                    className="break-all rounded-md border border-border bg-card px-2.5 py-2 font-mono text-xs text-foreground"
                  >
                    {item}
                  </li>
                ))}
              </ul>
            )}
          </div>

          <details className="group border-t border-border bg-card">
            <summary className="flex cursor-pointer list-none items-center gap-2 px-3.5 py-3 text-xs font-semibold text-primary transition-colors hover:bg-primary-bg focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-[var(--ring)] [&::-webkit-details-marker]:hidden">
              <Lightbulb aria-hidden="true" className="h-3.5 w-3.5" />
              How to fix it
              <ChevronDown
                aria-hidden="true"
                className="ml-auto h-3.5 w-3.5 transition-transform group-open:rotate-180"
              />
            </summary>
            <div className="space-y-3 border-t border-border bg-surface px-3.5 py-3">
              <div>
                <p className="text-[0.62rem] font-bold uppercase tracking-[0.16em] text-muted">Recommended fix</p>
                <p className="mt-1 text-sm leading-relaxed text-foreground">{recommendation}</p>
              </div>
              {(finding.actual || finding.expected) && (
                <div className="grid gap-2 sm:grid-cols-2">
                  {finding.actual && (
                    <div className="rounded-lg border border-border bg-card px-3 py-2">
                      <p className="text-[0.6rem] font-bold uppercase tracking-wide text-muted">Actual</p>
                      <p className="mt-0.5 break-words text-xs text-foreground">{finding.actual}</p>
                    </div>
                  )}
                  {finding.expected && (
                    <div className="rounded-lg border border-border bg-card px-3 py-2">
                      <p className="text-[0.6rem] font-bold uppercase tracking-wide text-muted">Expected</p>
                      <p className="mt-0.5 break-words text-xs text-foreground">{finding.expected}</p>
                    </div>
                  )}
                </div>
              )}
            </div>
          </details>

          <dl className="grid gap-x-4 gap-y-2 border-t border-border bg-card px-3.5 py-3 text-xs sm:grid-cols-2">
            <div className="flex justify-between gap-3">
              <dt className="text-muted">Source</dt>
              <dd className="font-medium text-foreground">{SOURCE_LABELS[finding.source]}</dd>
            </div>
            <div className="flex justify-between gap-3">
              <dt className="text-muted">Check id</dt>
              <dd className="break-all font-mono text-foreground">{finding.id}</dd>
            </div>
          </dl>
        </div>
      )}
    </li>
  );
}
