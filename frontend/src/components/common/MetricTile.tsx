import type { LucideIcon } from 'lucide-react';
import type { ReactNode } from 'react';
import { cn } from '../../utils/utils';
import { Skeleton } from '../ui/skeleton';

export interface MetricTileProps {
  label: string;
  /** `null` renders an en dash rather than a fake number. */
  value: string | number | null | undefined;
  hint?: ReactNode;
  icon?: LucideIcon;
  isLoading?: boolean;
  className?: string;
  /** Optional semantic accent for the icon / value. */
  tone?: 'default' | 'primary' | 'success' | 'warning' | 'danger';
}

const TONE_CLASSES: Record<NonNullable<MetricTileProps['tone']>, string> = {
  default: 'bg-surface text-muted',
  primary: 'bg-primary-bg text-primary',
  success: 'bg-success-bg text-success',
  warning: 'bg-warning-bg text-warning',
  danger: 'bg-danger-bg text-danger',
};

/** Compact KPI tile used across Dashboard / Reports / Backlinks. */
export function MetricTile({
  label,
  value,
  hint,
  icon: Icon,
  isLoading = false,
  className,
  tone = 'default',
}: MetricTileProps): JSX.Element {
  const display = value === null || value === undefined || value === '' ? '—' : value;

  return (
    <div className={cn('glass-card hover-lift rounded-2xl p-4', className)}>
      <div className="flex items-center justify-between gap-2">
        <p className="text-[0.64rem] font-semibold uppercase tracking-[0.16em] text-muted">{label}</p>
        {Icon && (
          <span className={cn('flex h-8 w-8 items-center justify-center rounded-xl', TONE_CLASSES[tone])}>
            <Icon aria-hidden="true" className="h-4 w-4" />
          </span>
        )}
      </div>
      {isLoading ? (
        <Skeleton className="mt-3 h-7 w-16" />
      ) : (
        <p className="mt-2 text-2xl font-bold tracking-tight tabular-nums text-foreground">{display}</p>
      )}
      {hint && <p className="mt-1 text-xs text-muted">{hint}</p>}
    </div>
  );
}
