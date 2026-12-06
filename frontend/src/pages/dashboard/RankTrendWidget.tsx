import type { ApiError } from '../../services/api/errors';
import type { OverviewResponse } from '../../types/api';
import { ChartCard } from '../../components/charts/ChartCard';
import { RankHistoryChart } from '../../components/charts/RankHistoryChart';
import { formatDateTime } from '../../utils/format';

export interface RankTrendWidgetProps {
  overview: OverviewResponse | null;
  isLoading: boolean;
  error: ApiError | null;
  onRetry: () => void;
}

/** Keyword position trend from `overview.rankTrend` (gaps where position is null). */
export function RankTrendWidget({ overview, isLoading, error, onRetry }: RankTrendWidgetProps): JSX.Element {
  const trend = overview?.rankTrend ?? [];
  const points = trend.map((entry) => ({
    checkedAt: entry.checkedAt,
    seriesKey: entry.keyword,
    position: entry.position,
  }));

  return (
    <ChartCard
      title="Keyword position trend"
      description="Ranking history for checked keywords. Gaps mean the site was not found in the checked depth."
      isLoading={isLoading}
      error={error}
      onRetry={onRetry}
      isEmpty={points.length === 0}
      emptyTitle="No ranking history yet"
      emptyDescription="Run a keyword rank check to start building history."
    >
      <div className="flex h-full flex-col gap-3">
        <div className="min-h-0 flex-1">
          <RankHistoryChart points={points} />
        </div>
        <p className="text-xs text-muted">
          {points.length} data point{points.length === 1 ? '' : 's'}
          {trend.length > 0 && ` · latest ${formatDateTime(trend[trend.length - 1]?.checkedAt ?? null)}`}
        </p>
      </div>
    </ChartCard>
  );
}
