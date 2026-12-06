import type { HTMLAttributes, ReactNode } from 'react';
import { AlertCircle, AlertTriangle, CheckCircle2, Info } from 'lucide-react';
import { cn } from '../../utils/utils';

export type AlertVariant = 'info' | 'success' | 'warning' | 'danger';

const STYLES: Record<AlertVariant, string> = {
  info: 'border-info/20 bg-info-bg text-foreground',
  success: 'border-success/20 bg-success-bg text-foreground',
  warning: 'border-warning/20 bg-warning-bg text-foreground',
  danger: 'border-danger/20 bg-danger-bg text-foreground',
};

const ICONS: Record<AlertVariant, typeof Info> = {
  info: Info,
  success: CheckCircle2,
  warning: AlertTriangle,
  danger: AlertCircle,
};

const ICON_COLOR: Record<AlertVariant, string> = {
  info: 'text-info',
  success: 'text-success',
  warning: 'text-warning',
  danger: 'text-danger',
};

export interface AlertProps extends Omit<HTMLAttributes<HTMLDivElement>, 'title'> {
  variant?: AlertVariant;
  /** Heading rendered above the body (unlike the native string `title` tooltip). */
  title?: ReactNode;
}

export function Alert({ variant = 'info', title, className, children, ...props }: AlertProps): JSX.Element {
  const Icon = ICONS[variant];
  return (
    <div
      role="alert"
      className={cn('flex gap-3 rounded-xl border p-4 text-sm backdrop-blur-sm', STYLES[variant], className)}
      {...props}
    >
      <Icon aria-hidden="true" className={cn('mt-0.5 h-4 w-4 shrink-0', ICON_COLOR[variant])} />
      <div className="min-w-0">
        {title && <p className="mb-1 font-semibold text-foreground">{title}</p>}
        <div className="text-muted [&_a]:text-primary [&_a]:underline">{children}</div>
      </div>
    </div>
  );
}
