import { AlertOctagon, RefreshCw, ServerOff } from 'lucide-react';
import type { ApiError } from '../../services/api/errors';
import { describeErrorCode } from '../../services/api/errors';
import { cn } from '../../utils/utils';
import { Button } from './button';

export interface ErrorStateProps {
  error: ApiError;
  onRetry?: () => void;
  className?: string;
  compact?: boolean;
}

/** Error panel with the contract error code, message and a Retry action. */
export function ErrorState({ error, onRetry, className, compact = false }: ErrorStateProps): JSX.Element {
  const hint = describeErrorCode(error.code);
  const isNetwork = error.code === 'NETWORK';
  const Icon = isNetwork ? ServerOff : AlertOctagon;

  return (
    <div
      role="alert"
      className={cn(
        'glass-card flex flex-col items-center justify-center gap-3 rounded-2xl px-6 text-center',
        compact ? 'py-6' : 'py-10',
        className,
      )}
    >
      <span className="flex h-11 w-11 items-center justify-center rounded-full bg-danger-bg text-danger">
        <Icon aria-hidden="true" className="h-5 w-5" />
      </span>
      <div className="space-y-1">
        <p className="text-sm font-semibold text-foreground">
          {isNetwork ? 'Backend not connected' : (hint ?? 'Something went wrong')}
        </p>
        <p className="mx-auto max-w-lg text-sm text-muted">{error.message}</p>
        {isNetwork && (
          <p className="mx-auto max-w-lg text-xs leading-relaxed text-muted">
            The API may still be starting. The workspace retries automatically; you can also retry now.
          </p>
        )}
        <p className="text-xs text-muted">
          <span className="font-mono">{error.code}</span>
          <span className="px-1.5">·</span>
          <span>HTTP {error.status || '—'}</span>
        </p>
      </div>
      {onRetry && (
        <Button variant="secondary" size="sm" onClick={onRetry}>
          <RefreshCw aria-hidden="true" className="h-3.5 w-3.5" />
          Retry
        </Button>
      )}
    </div>
  );
}
