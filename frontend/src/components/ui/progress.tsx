import { cn } from '../../utils/utils';

export type ProgressTone = 'primary' | 'success' | 'warning' | 'danger';

const TONES: Record<ProgressTone, string> = {
  primary: 'bg-brand-gradient shadow-[0_0_14px_-4px_var(--primary)]',
  success: 'bg-success shadow-[0_0_14px_-4px_var(--success)]',
  warning: 'bg-warning',
  danger: 'bg-danger',
};

export interface ProgressProps {
  /** 0–100. */
  value: number;
  tone?: ProgressTone;
  className?: string;
  label?: string;
}

export function Progress({ value, tone = 'primary', className, label }: ProgressProps): JSX.Element {
  const clamped = Math.max(0, Math.min(100, value));
  return (
    <div
      role="progressbar"
      aria-valuemin={0}
      aria-valuemax={100}
      aria-valuenow={Math.round(clamped)}
      aria-label={label}
      className={cn('h-1.5 w-full overflow-hidden rounded-full bg-surface/80', className)}
    >
      <div className={cn('h-full rounded-full transition-all duration-500 ease-spring', TONES[tone])} style={{ width: `${clamped}%` }} />
    </div>
  );
}

/** Score → tone mapping shared by progress bars and score badges. */
export function toneForScore(score: number): ProgressTone {
  if (score >= 90) return 'success';
  if (score >= 70) return 'primary';
  if (score >= 50) return 'warning';
  return 'danger';
}
