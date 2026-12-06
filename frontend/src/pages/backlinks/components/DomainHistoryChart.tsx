import { useState } from 'react';
import type { DomainHistoryPoint } from '../../../types/api';
import { ChartCard } from '../../../components/charts/ChartCard';
import { DomainMetricChart, type DomainMetricKey } from '../../../components/charts/DomainMetricChart';
import { Tabs, type TabItem } from '../../../components/ui/tabs';

export interface DomainHistoryChartProps {
  history: DomainHistoryPoint[];
  /** Provider's metric name, e.g. "Domain Rank". */
  metricName: string;
  isLoading?: boolean;
}

/** Domain metric history with a metric switcher (never relabels the provider's metric). */
export function DomainHistoryChart({ history, metricName, isLoading = false }: DomainHistoryChartProps): JSX.Element {
  const [metric, setMetric] = useState<DomainMetricKey>('domainRank');

  const items: TabItem[] = [
    { id: 'domainRank', label: metricName },
    { id: 'referringDomains', label: 'Referring domains' },
    { id: 'backlinks', label: 'Backlinks' },
  ];

  const hasData = history.some((point) => point[metric] !== null);

  return (
    <ChartCard
      title="Metric history"
      description="Recorded provider snapshots. Missing values stay as gaps."
      isLoading={isLoading}
      isEmpty={!hasData}
      emptyTitle="No history recorded yet"
      emptyDescription="History builds up as this domain is looked up over time."
      actions={
        <Tabs
          label="Domain metric"
          items={items}
          value={metric}
          onChange={(id) => setMetric(id as DomainMetricKey)}
        />
      }
    >
      <DomainMetricChart data={history} metric={metric} />
    </ChartCard>
  );
}
