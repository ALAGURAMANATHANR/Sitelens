import type { ReactNode } from 'react';
import { BarChart3 } from 'lucide-react';
import type { ApiError } from '../../services/api/errors';
import { cn } from '../../utils/utils';
import { Card, CardContent, CardHeader, CardTitle } from '../ui/card';
import { EmptyState } from '../ui/empty-state';
import { ErrorState } from '../ui/error-state';
import { Skeleton } from '../ui/skeleton';

export interface ChartCardProps {
  title: string;
  description?: ReactNode;
  actions?: ReactNode;
  isLoading?: boolean;
  error?: ApiError | null;
  onRetry?: () => void;
  /** When true, a friendly empty message is shown instead of an empty axis. */
  isEmpty?: boolean;
  emptyTitle?: string;
  emptyDescription?: ReactNode;
  /** Height of the chart area in pixels. */
  height?: number;
  className?: string;
  children: ReactNode;
}

/**
 * Card wrapper for charts: handles loading (skeletons), errors (Retry) and the
 * empty dataset branch (so charts never render a misleading empty axis).
 */
export function ChartCard({
  title,
  description,
  actions,
  isLoading = false,
  error = null,
  onRetry,
  isEmpty = false,
  emptyTitle = 'No data yet',
  emptyDescription,
  height = 260,
  className,
  children,
}: ChartCardProps): JSX.Element {
  const showChart = !isLoading && !error && !isEmpty;

  return (
    <Card className={className}>
      <CardHeader className="flex-row items-start justify-between gap-4 space-y-0">
        <div className="min-w-0 space-y-1">
          <CardTitle>{title}</CardTitle>
          {description && <p className="text-sm text-muted">{description}</p>}
        </div>
        {actions && <div className="flex shrink-0 items-center gap-2">{actions}</div>}
      </CardHeader>
      <CardContent>
        {isLoading ? (
          <div style={{ height }} className="flex items-end gap-2">
            <Skeleton className="h-[35%] flex-1" />
            <Skeleton className="h-[60%] flex-1" />
            <Skeleton className="h-[45%] flex-1" />
            <Skeleton className="h-[80%] flex-1" />
            <Skeleton className="h-[55%] flex-1" />
          </div>
        ) : error ? (
          <ErrorState error={error} onRetry={onRetry} compact />
        ) : isEmpty ? (
          <EmptyState icon={BarChart3} title={emptyTitle} description={emptyDescription} className="py-10" />
        ) : (
          <div className={cn('w-full')} style={{ height }}>
            {children}
          </div>
        )}
      </CardContent>
    </Card>
  );
}
