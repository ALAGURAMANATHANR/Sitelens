import { Info, MapPinned } from 'lucide-react';
import type { ReaAnalytics } from '../../types/api';
import { Badge } from '../ui/badge';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '../ui/card';
import { Progress, toneForScore } from '../ui/progress';
import { cn } from '../../utils/utils';

export interface ReaLocationCardProps {
  rea?: ReaAnalytics | null;
  className?: string;
}

const GRADE_VARIANT = {
  A: 'success',
  B: 'success',
  C: 'primary',
  D: 'warning',
  E: 'warning',
  F: 'danger',
} as const;

/** On-page real-estate/local location evidence, separate from market value. */
export function ReaLocationCard({ rea, className }: ReaLocationCardProps): JSX.Element {
  const location = rea?.location ?? null;

  if (!location) {
    return (
      <Card className={cn('overflow-hidden', className)}>
        <CardHeader>
          <div className="flex flex-wrap items-center gap-2">
            <CardTitle className="flex items-center gap-2">
              <MapPinned className="h-4 w-4 text-primary" aria-hidden="true" />
              REA location grade
            </CardTitle>
            <Badge variant="outline">Unavailable</Badge>
          </div>
          <CardDescription>
            Location evidence is calculated from the audited page markup, not from a market dataset.
          </CardDescription>
        </CardHeader>
        <CardContent>
          <p className="text-sm text-muted">
            {rea?.locationReason ??
              'This stored report predates REA analytics. Run a new site audit to calculate the location grade.'}
          </p>
        </CardContent>
      </Card>
    );
  }

  const gradeVariant = GRADE_VARIANT[location.grade as keyof typeof GRADE_VARIANT] ?? 'neutral';

  return (
    <Card className={cn('overflow-hidden', className)}>
      <CardHeader className="flex-row items-start justify-between gap-4 space-y-0">
        <div>
          <CardTitle className="flex items-center gap-2">
            <MapPinned className="h-4 w-4 text-primary" aria-hidden="true" />
            REA location grade
          </CardTitle>
          <CardDescription className="mt-1">
            On-page real-estate and local-search evidence. Not a market grade or property valuation.
          </CardDescription>
        </div>
        <Badge variant={gradeVariant}>{location.grade}</Badge>
      </CardHeader>
      <CardContent className="space-y-5">
        <div className="flex items-center gap-4 rounded-2xl border border-border bg-surface/70 p-5">
          <div className="flex h-16 w-16 shrink-0 items-center justify-center rounded-2xl bg-primary text-2xl font-bold text-primary-foreground shadow-glow">
            {location.grade}
          </div>
          <div className="min-w-0">
            <p className="text-2xl font-semibold tracking-tight text-foreground">{location.score}/100</p>
            <p className="text-sm text-muted">{location.label}</p>
            <p className="mt-1 text-[0.68rem] text-muted">
              Weighted from entity, address, service-area, contact and trust evidence.
            </p>
          </div>
        </div>

        <div className="space-y-4">
          {location.indices.map((index) => (
            <div key={index.key} className="space-y-1.5">
              <div className="flex items-center justify-between gap-3 text-xs">
                <span className="font-medium text-foreground">{index.label}</span>
                <span className="tabular-nums text-muted">
                  {index.score}/100 · weight {index.weight}%
                </span>
              </div>
              <Progress value={index.score} tone={toneForScore(index.score)} label={index.label} />
              <p className="text-[0.68rem] leading-4 text-muted">{index.evidence}</p>
            </div>
          ))}
        </div>

        <div>
          <p className="text-[0.68rem] font-semibold uppercase tracking-[0.16em] text-muted">
            Evidence detected
          </p>
          <div className="mt-2 flex flex-wrap gap-1.5">
            {location.signals.map((signal) => (
              <Badge key={signal} variant="outline">
                {signal}
              </Badge>
            ))}
          </div>
        </div>

        <details className="rounded-xl border border-border bg-card p-4 text-xs text-muted">
          <summary className="flex cursor-pointer items-center gap-2 font-medium text-foreground">
            <Info className="h-3.5 w-3.5 text-primary" aria-hidden="true" />
            What this grade does and does not mean
          </summary>
          <ul className="mt-3 space-y-1.5">
            {location.limitations.map((limitation) => (
              <li key={limitation} className="flex gap-2">
                <span className="mt-1 h-1 w-1 shrink-0 rounded-full bg-primary" aria-hidden="true" />
                {limitation}
              </li>
            ))}
          </ul>
        </details>
      </CardContent>
    </Card>
  );
}
