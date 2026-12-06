import { useMemo, useState, type ReactNode } from 'react';
import {
  AlertTriangle,
  AlignLeft,
  Braces,
  CheckCircle2,
  ChevronDown,
  CircleSlash2,
  FileText,
  Gauge,
  Globe2,
  Image as ImageIcon,
  Info,
  Layers3,
  Link2,
  Search,
  ShieldCheck,
  XCircle,
  type LucideIcon,
} from 'lucide-react';
import type { AuditCategory, AuditFinding, FindingPriority } from '../../../types/api';
import { Badge, type BadgeVariant } from '../../../components/ui/badge';
import { EmptyState } from '../../../components/ui/empty-state';
import {
  PRIORITY_META,
  PRIORITY_ORDER,
  priorityOf,
} from '../../../components/common/SeverityBadge';
import { toneForScore } from '../../../components/ui/progress';
import { cn } from '../../../utils/utils';
import { FindingRow, type FindingImpact } from './FindingRow';

export interface FindingsAccordionProps {
  findings: AuditFinding[];
  categories: AuditCategory[];
  /** Group ids currently expanded. Owned by the report page so summary buttons can open a group. */
  openGroups: readonly string[];
  onToggleGroup: (groupId: string) => void;
}

interface FindingGroup {
  id: string;
  label: string;
  description: string;
  count: number;
  findings: AuditFinding[];
  icon: LucideIcon;
  tone: string;
  badge?: { label: string; variant: BadgeVariant };
}

const PRIORITY_ICONS: Record<FindingPriority, LucideIcon> = {
  error: XCircle,
  warning: AlertTriangle,
  notice: Info,
  passed: CheckCircle2,
  unavailable: CircleSlash2,
};

const PRIORITY_TONE: Record<FindingPriority, string> = {
  error: 'bg-danger-bg text-danger',
  warning: 'bg-warning-bg text-warning',
  notice: 'bg-info-bg text-info',
  passed: 'bg-success-bg text-success',
  unavailable: 'bg-surface text-muted',
};

const SCORE_TONE: Record<ReturnType<typeof toneForScore>, string> = {
  success: 'bg-success-bg text-success',
  primary: 'bg-primary-bg text-primary',
  warning: 'bg-warning-bg text-warning',
  danger: 'bg-danger-bg text-danger',
};

const SCORE_BADGE: Record<ReturnType<typeof toneForScore>, BadgeVariant> = {
  success: 'success',
  primary: 'primary',
  warning: 'warning',
  danger: 'danger',
};

const CATEGORY_ICONS: Record<string, LucideIcon> = {
  titles: FileText,
  metadata: Search,
  content: AlignLeft,
  images: ImageIcon,
  links: Link2,
  technical: ShieldCheck,
  social: Globe2,
  'structured-data': Braces,
  performance: Gauge,
};

function sortFindings(findings: AuditFinding[]): AuditFinding[] {
  return findings.slice().sort((a, b) => {
    const priorityDiff = PRIORITY_ORDER.indexOf(priorityOf(a)) - PRIORITY_ORDER.indexOf(priorityOf(b));
    return priorityDiff || a.label.localeCompare(b.label);
  });
}

function humanizeCategory(category: string): string {
  const label = category.replace(/[-_]+/g, ' ').trim();
  return label ? `${label.charAt(0).toUpperCase()}${label.slice(1)}` : 'Uncategorised';
}

/**
 * Maximum score contribution at risk, derived from the documented category-weight rules:
 * an error can remove the full category weight and a warning up to one third of it.
 */
function impactFor(finding: AuditFinding, categories: AuditCategory[]): FindingImpact {
  const priority = priorityOf(finding);
  const weight = categories.find((category) => category.key === finding.category)?.weight ?? 0;

  if (priority === 'error' && weight > 0) {
    return {
      label: `Up to -${weight} pts`,
      description: `Full ${weight}-point category weight is at risk.`,
      variant: 'danger',
    };
  }
  if (priority === 'warning' && weight > 0) {
    const points = Math.round((weight / 3) * 10) / 10;
    return {
      label: `Up to -${points} pts`,
      description: `One third of the ${weight}-point category weight is at risk.`,
      variant: 'warning',
    };
  }
  if (priority === 'notice') {
    return {
      label: 'No score impact',
      description: 'Notices are informational and never reduce the core health score.',
      variant: 'info',
    };
  }
  if (priority === 'passed') {
    return {
      label: 'No score impact',
      description: 'This check passes, so it does not remove health score points.',
      variant: 'success',
    };
  }
  if (priority === 'unavailable') {
    return {
      label: 'Not scored',
      description: 'This check was not performed, so its impact is unverified.',
      variant: 'neutral',
    };
  }
  return {
    label: 'Not scored',
    description: 'No category weight was reported for this finding.',
    variant: 'neutral',
  };
}

export function FindingsAccordion({
  findings,
  categories,
  openGroups,
  onToggleGroup,
}: FindingsAccordionProps): JSX.Element {
  const [expandedFindings, setExpandedFindings] = useState<string[]>([]);

  const toggleFinding = (findingId: string) => {
    setExpandedFindings((current) =>
      current.includes(findingId) ? current.filter((id) => id !== findingId) : [...current, findingId],
    );
  };

  const priorityGroups = useMemo<FindingGroup[]>(
    () =>
      PRIORITY_ORDER.flatMap((priority) => {
        const groupFindings = sortFindings(findings.filter((finding) => priorityOf(finding) === priority));
        if (groupFindings.length === 0) return [];

        return [
          {
            id: `priority-${priority}`,
            label: PRIORITY_META[priority].filterLabel,
            description: PRIORITY_META[priority].description,
            count: groupFindings.length,
            findings: groupFindings,
            icon: PRIORITY_ICONS[priority],
            tone: PRIORITY_TONE[priority],
          },
        ];
      }),
    [findings],
  );

  const categoryLabels = useMemo(() => {
    const labels = new Map(categories.map((category) => [category.key, category.label]));
    for (const finding of findings) {
      if (!labels.has(finding.category)) {
        labels.set(finding.category, humanizeCategory(finding.category));
      }
    }
    return labels;
  }, [categories, findings]);

  const healthImpacts = useMemo(
    () => new Map(findings.map((finding) => [finding.id, impactFor(finding, categories)])),
    [categories, findings],
  );

  const categoryGroups = useMemo<FindingGroup[]>(() => {
    const grouped = new Map<string, AuditFinding[]>();
    for (const finding of findings) {
      const bucket = grouped.get(finding.category) ?? [];
      bucket.push(finding);
      grouped.set(finding.category, bucket);
    }

    const groups: Array<{ category: AuditCategory | null; findings: AuditFinding[] }> = categories.map(
      (category) => ({ category, findings: grouped.get(category.key) ?? [] }),
    );
    const known = new Set(categories.map((category) => category.key));
    for (const [key, groupFindings] of grouped) {
      if (!known.has(key)) groups.push({ category: null, findings: groupFindings });
    }

    return groups.map(({ category, findings: groupFindings }) => {
      const sorted = sortFindings(groupFindings);
      const label = category?.label ?? humanizeCategory(sorted[0]?.category ?? 'other');
      const tone = category ? toneForScore(category.score) : 'primary';

      return {
        id: `category-${category?.key ?? sorted[0]?.category ?? 'other'}`,
        label,
        description: category
          ? `${category.score}/${category.maxScore} category score · weight ${category.weight}`
          : 'Findings without a matching category score.',
        count: sorted.length,
        findings: sorted,
        icon: CATEGORY_ICONS[category?.key ?? ''] ?? Layers3,
        tone: SCORE_TONE[tone],
        badge: category
          ? { label: `${category.score}/100`, variant: SCORE_BADGE[tone] }
          : undefined,
      };
    });
  }, [categories, findings]);

  if (findings.length === 0) {
    return (
      <EmptyState
        title="No findings in this audit"
        description="The audit returned no issues or checks to display."
        className="py-8"
      />
    );
  }

  return (
    <div className="grid gap-6 xl:grid-cols-2 xl:items-start">
      <AccordionSection
        id="severity-groups-heading"
        eyebrow="Issues"
        title="By severity"
        description="Expand a severity level to review every issue and its inline remediation guide."
        count={findings.length}
      >
        {priorityGroups.map((group) => (
          <GroupAccordion
            key={group.id}
            group={group}
            expanded={openGroups.includes(group.id)}
            onToggle={() => onToggleGroup(group.id)}
            expandedFindings={expandedFindings}
            onToggleFinding={toggleFinding}
            categoryLabels={categoryLabels}
            healthImpacts={healthImpacts}
          />
        ))}
      </AccordionSection>

      <AccordionSection
        id="category-groups-heading"
        eyebrow="Checks"
        title="By category"
        description="Expand a category to see the checks that produced its weighted score."
        count={categories.length}
        countLabel="categories"
      >
        {categoryGroups.map((group) => (
          <GroupAccordion
            key={group.id}
            group={group}
            expanded={openGroups.includes(group.id)}
            onToggle={() => onToggleGroup(group.id)}
            expandedFindings={expandedFindings}
            onToggleFinding={toggleFinding}
            categoryLabels={categoryLabels}
            healthImpacts={healthImpacts}
          />
        ))}
      </AccordionSection>
    </div>
  );
}

interface AccordionSectionProps {
  id: string;
  eyebrow: string;
  title: string;
  description: string;
  count: number;
  countLabel?: string;
  children: ReactNode;
}

function AccordionSection({
  id,
  eyebrow,
  title,
  description,
  count,
  countLabel = 'findings',
  children,
}: AccordionSectionProps): JSX.Element {
  return (
    <section aria-labelledby={id} className="min-w-0">
      <header className="mb-3 flex flex-wrap items-start justify-between gap-2">
        <div>
          <p className="text-[0.62rem] font-bold uppercase tracking-[0.18em] text-primary">{eyebrow}</p>
          <h3 id={id} className="mt-0.5 text-sm font-semibold text-foreground">
            {title}
          </h3>
          <p className="mt-1 max-w-md text-xs leading-relaxed text-muted">{description}</p>
        </div>
        <Badge variant="neutral">
          {count} {countLabel}
        </Badge>
      </header>
      <div className="space-y-2">{children}</div>
    </section>
  );
}

interface GroupAccordionProps {
  group: FindingGroup;
  expanded: boolean;
  onToggle: () => void;
  expandedFindings: string[];
  onToggleFinding: (findingId: string) => void;
  categoryLabels: Map<string, string>;
  healthImpacts: Map<string, FindingImpact>;
}

function GroupAccordion({
  group,
  expanded,
  onToggle,
  expandedFindings,
  onToggleFinding,
  categoryLabels,
  healthImpacts,
}: GroupAccordionProps): JSX.Element {
  const Icon = group.icon;
  const buttonId = `finding-group-button-${group.id}`;
  const panelId = `finding-group-panel-${group.id}`;

  return (
    <div
      id={`finding-group-${group.id}`}
      className={cn(
        'scroll-mt-28 overflow-hidden rounded-2xl border border-border/80 bg-surface/35 transition-all duration-200 ease-spring hover:border-primary/40',
        expanded && 'border-primary/60 bg-surface/50 shadow-glow',
      )}
    >
      <button
        id={buttonId}
        type="button"
        onClick={onToggle}
        aria-expanded={expanded}
        aria-controls={panelId}
        className="flex w-full items-start gap-3 p-3.5 text-left focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-[var(--ring)]"
      >
        <span className={cn('flex h-9 w-9 shrink-0 items-center justify-center rounded-lg', group.tone)}>
          <Icon aria-hidden="true" className="h-4 w-4" />
        </span>
        <span className="min-w-0 flex-1">
          <span className="flex flex-wrap items-center gap-2">
            <span className="text-sm font-semibold text-foreground">{group.label}</span>
            <Badge variant="neutral">
              {group.count} {group.count === 1 ? 'issue' : 'issues'}
            </Badge>
            {group.badge && <Badge variant={group.badge.variant}>{group.badge.label}</Badge>}
          </span>
          <span className="mt-0.5 block text-xs leading-relaxed text-muted">{group.description}</span>
        </span>
        <ChevronDown
          aria-hidden="true"
          className={cn(
            'mt-1 h-4 w-4 shrink-0 text-muted transition-transform',
            expanded && 'rotate-180',
          )}
        />
      </button>

      {expanded && (
        <div
          id={panelId}
          role="region"
          aria-labelledby={buttonId}
          className="border-t border-border bg-surface p-2.5"
        >
          {group.findings.length === 0 ? (
            <p className="px-1.5 py-2 text-sm text-muted">No findings were recorded in this group.</p>
          ) : (
            <ul className="space-y-2">
              {group.findings.map((finding) => (
                <FindingRow
                  key={`${group.id}-${finding.id}`}
                  finding={finding}
                  categoryLabel={categoryLabels.get(finding.category) ?? humanizeCategory(finding.category)}
                  healthImpact={
                    healthImpacts.get(finding.id) ?? {
                      label: 'Not scored',
                      description: 'No category weight was reported for this finding.',
                      variant: 'neutral',
                    }
                  }
                  scope={group.id}
                  expanded={expandedFindings.includes(finding.id)}
                  onToggle={() => onToggleFinding(finding.id)}
                />
              ))}
            </ul>
          )}
        </div>
      )}
    </div>
  );
}
