import type { HTMLAttributes } from 'react';
import { cn } from '../../utils/utils';

export type BadgeVariant = 'neutral' | 'primary' | 'success' | 'warning' | 'danger' | 'info' | 'outline';

const VARIANT_CLASSES: Record<BadgeVariant, string> = {
  neutral: 'border border-border/70 bg-surface/70 text-muted',
  primary: 'badge-glow border border-primary/25 bg-primary-bg text-primary',
  success: 'border border-success/25 bg-success-bg text-success',
  warning: 'border border-warning/25 bg-warning-bg text-warning',
  danger: 'border border-danger/25 bg-danger-bg text-danger',
  info: 'border border-info/25 bg-info-bg text-info',
  outline: 'border border-border bg-transparent text-foreground',
};

export interface BadgeProps extends HTMLAttributes<HTMLSpanElement> {
  /** Semantic tone; defaults to the quiet `neutral` pill. */
  variant?: BadgeVariant;
}

export function Badge({ variant = 'neutral', className, ...props }: BadgeProps): JSX.Element {
  return (
    <span
      className={cn(
        'inline-flex items-center gap-1 whitespace-nowrap rounded-full px-2.5 py-0.5 text-[0.68rem] font-semibold leading-5',
        VARIANT_CLASSES[variant],
        className,
      )}
      {...props}
    />
  );
}
