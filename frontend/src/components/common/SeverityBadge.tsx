import type { AuditFinding, FindingPriority, FindingSeverity } from '../../types/api';
import { Badge, type BadgeVariant } from '../ui/badge';

interface SeverityMeta {
  label: string;
  variant: BadgeVariant;
  /** Explanation shown as the title attribute / in the filter list. */
  description: string;
}

export const SEVERITY_META: Record<FindingSeverity, SeverityMeta> = {
  critical: {
    label: 'Critical',
    variant: 'danger',
    description: 'Must be fixed — these issues directly harm indexing or ranking.',
  },
  warning: {
    label: 'Warning',
    variant: 'warning',
    description: 'Recommended improvements.',
  },
  passed: {
    label: 'Passed',
    variant: 'success',
    description: 'Checks that passed.',
  },
  info: {
    label: 'Info',
    variant: 'info',
    description: 'Informational findings.',
  },
  unavailable: {
    label: 'Not performed',
    variant: 'neutral',
    description: 'Not performed / requires configuration.',
  },
};

export const SEVERITY_ORDER: FindingSeverity[] = ['critical', 'warning', 'passed', 'info', 'unavailable'];

interface PriorityMeta {
  label: string;
  filterLabel: string;
  variant: BadgeVariant;
  description: string;
}

export const PRIORITY_META: Record<FindingPriority, PriorityMeta> = {
  error: {
    label: 'Error',
    filterLabel: 'Errors',
    variant: 'danger',
    description: 'Critical impact — fix first. Errors heavily reduce the health score.',
  },
  warning: {
    label: 'Warning',
    filterLabel: 'Warnings',
    variant: 'warning',
    description: 'Medium impact — recommended improvements that moderately reduce the score.',
  },
  notice: {
    label: 'Notice',
    filterLabel: 'Notices',
    variant: 'info',
    description: 'Low / informational impact. Notices never reduce the core health score.',
  },
  passed: {
    label: 'Passed',
    filterLabel: 'Passed',
    variant: 'success',
    description: 'Checks that passed.',
  },
  unavailable: {
    label: 'Not run',
    filterLabel: 'Not run',
    variant: 'neutral',
    description: 'Not performed / requires configuration. Excluded from the score.',
  },
};

export const PRIORITY_ORDER: FindingPriority[] = ['error', 'warning', 'notice', 'passed', 'unavailable'];

export function priorityOf(finding: Pick<AuditFinding, 'priority' | 'severity'>): FindingPriority {
  if (finding.priority) {
    return finding.priority;
  }
  return finding.severity === 'critical'
    ? 'error'
    : finding.severity === 'info'
      ? 'notice'
      : finding.severity;
}

/** Counts findings per actionable tier, keeping the canonical order. */
export function countByPriority(
  findings: AuditFinding[],
): Array<{ priority: FindingPriority; count: number }> {
  const counts = new Map<FindingPriority, number>();
  for (const finding of findings) {
    const priority = priorityOf(finding);
    counts.set(priority, (counts.get(priority) ?? 0) + 1);
  }
  return PRIORITY_ORDER.map((priority) => ({ priority, count: counts.get(priority) ?? 0 })).filter(
    (entry) => entry.count > 0,
  );
}

export function severityLabel(severity: FindingSeverity): string {
  return SEVERITY_META[severity].label;
}

export interface SeverityBadgeProps {
  severity: FindingSeverity;
  className?: string;
}

/** Distinct rendering for every finding severity (unavailable = neutral "Not performed"). */
export function SeverityBadge({ severity, className }: SeverityBadgeProps): JSX.Element {
  const meta = SEVERITY_META[severity];
  return (
    <Badge variant={meta.variant} className={className} title={meta.description}>
      {meta.label}
    </Badge>
  );
}

export interface PriorityBadgeProps {
  priority: FindingPriority;
  className?: string;
}

/** Public issue tier: Error / Warning / Notice / Passed / Not run. */
export function PriorityBadge({ priority, className }: PriorityBadgeProps): JSX.Element {
  const meta = PRIORITY_META[priority];
  return (
    <Badge variant={meta.variant} className={className} title={meta.description}>
      {meta.label}
    </Badge>
  );
}

/** Counts findings per severity, keeping the canonical order. */
export function countBySeverity(
  findings: Array<{ severity: FindingSeverity }>,
): Array<{ severity: FindingSeverity; count: number }> {
  const counts = new Map<FindingSeverity, number>();
  for (const finding of findings) {
    counts.set(finding.severity, (counts.get(finding.severity) ?? 0) + 1);
  }
  return SEVERITY_ORDER.map((severity) => ({ severity, count: counts.get(severity) ?? 0 })).filter(
    (entry) => entry.count > 0,
  );
}
