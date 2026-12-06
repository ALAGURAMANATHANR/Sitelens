import { Area, AreaChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import type { DomainRatingResponse } from '../../../types/api';
import { formatDate, formatDateTime, formatNumber } from '../../../utils/format';
import { ChartCard } from '../../../components/charts/ChartCard';
import { DomainMetricChart } from '../../../components/charts/DomainMetricChart';
import { ScoreRing } from '../../../components/common/ScoreRing';
import { Card, CardContent, CardHeader, CardTitle } from '../../../components/ui/card';
import { colorAt, useThemeColors } from '../../../components/charts/chartTheme';

export function BacklinkAnalyticsCharts({ result }: { result: DomainRatingResponse }): JSX.Element {
  const theme = useThemeColors();
  const yearAgo = new Date();
  yearAgo.setFullYear(yearAgo.getFullYear() - 1);
  const history = result.history
    .filter((point) => new Date(point.recordedAt).getTime() >= yearAgo.getTime())
    .sort((left, right) => left.recordedAt.localeCompare(right.recordedAt));
  const rankHistory = history.filter((point) => point.domainRank !== null);
  const referringHistory = history.filter((point) => point.referringDomains !== null);
  const backlinkHistory = history.filter((point) => point.backlinks !== null);

  return (
    <div className="space-y-4">
      <div className="grid gap-4 xl:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle>Authority score and organic balance</CardTitle>
            <p className="text-sm text-muted">Provider authority score is available; organic traffic is not returned by this provider.</p>
          </CardHeader>
          <CardContent className="flex min-h-56 flex-wrap items-center justify-center gap-8">
            <div className="flex flex-col items-center gap-2">
              <ScoreRing score={result.metrics.domainRank} size={136} label={result.metricName} />
              <span className="text-xs font-medium text-muted">{result.metricName}</span>
            </div>
            <div className="min-w-36 space-y-3">
              <ProfileValue label="Link power · referring domains" value={result.metrics.referringDomains} />
              <ProfileValue label="Organic traffic" value={null} />
            </div>
          </CardContent>
        </Card>

        <ChartCard
          title="Authority score trend"
          description={`Past 12 months of saved provider snapshots · ${result.metricName}`}
          isEmpty={rankHistory.length === 0}
          emptyTitle="No authority history yet"
          emptyDescription="A trend appears after additional provider snapshots are recorded."
        >
          <DomainMetricChart data={history} metric="domainRank" />
        </ChartCard>
      </div>

      <div className="grid gap-4 xl:grid-cols-2">
        <GrowthChart
          title="Referring domains growth"
          history={history}
          metric="referringDomains"
          isEmpty={referringHistory.length < 2}
        />
        <GrowthChart title="Backlinks growth" history={history} metric="backlinks" isEmpty={backlinkHistory.length < 2} />
      </div>

      <div className="grid gap-4 xl:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle>Link distribution network</CardTitle>
            <p className="text-sm text-muted">A referring-domain node breakdown requires link graph data.</p>
          </CardHeader>
          <CardContent className="flex h-56 items-center justify-center">
            <div className="text-center">
              <div className="mx-auto flex h-16 w-16 items-center justify-center rounded-full border border-dashed border-border text-sm font-semibold text-muted">No data</div>
              <p className="mt-3 text-sm font-medium text-foreground">Network graph unavailable</p>
              <p className="mt-1 max-w-xs text-xs text-muted">The connected provider returns totals, not individual referring domains or link edges.</p>
            </div>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Link and traffic profile</CardTitle>
            <p className="text-sm text-muted">Radar comparison needs organic traffic data, which is currently unavailable.</p>
          </CardHeader>
          <CardContent className="flex h-56 items-center justify-center">
            <div className="text-center">
              <p className="text-sm font-medium text-foreground">Profile comparison unavailable</p>
              <p className="mt-1 max-w-xs text-xs text-muted">No radar values are plotted until the provider returns comparable traffic and link metrics.</p>
            </div>
          </CardContent>
        </Card>
      </div>
    </div>
  );
}

function ProfileValue({ label, value }: { label: string; value: number | null }): JSX.Element {
  return (
    <div className="border-l-2 border-border pl-3">
      <p className="text-xs text-muted">{label}</p>
      <p className="mt-0.5 text-sm font-semibold tabular-nums text-foreground">{value === null ? 'Unavailable' : formatNumber(value)}</p>
    </div>
  );
}

function GrowthChart({
  title,
  history,
  metric,
  isEmpty,
}: {
  title: string;
  history: DomainRatingResponse['history'];
  metric: 'referringDomains' | 'backlinks';
  isEmpty: boolean;
}): JSX.Element {
  const theme = useThemeColors();
  const points = history
    .filter((point) => point[metric] !== null)
    .map((point) => ({
      label: formatDate(point.recordedAt),
      tooltipLabel: formatDateTime(point.recordedAt),
      value: point[metric],
    }));
  const color = colorAt(theme, metric === 'backlinks' ? 1 : 2);

  return (
    <ChartCard
      title={title}
      description="Recorded provider snapshots; no values are interpolated."
      isEmpty={isEmpty}
      emptyTitle={points.length === 0 ? 'No history recorded yet' : 'More snapshots needed'}
      emptyDescription="Growth becomes meaningful after at least two recorded lookups."
    >
      <ResponsiveContainer width="100%" height="100%">
        <AreaChart data={points} margin={{ top: 8, right: 12, bottom: 0, left: 0 }}>
          <defs>
            <linearGradient id={`fill-${metric}`} x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stopColor={color} stopOpacity={0.22} />
              <stop offset="100%" stopColor={color} stopOpacity={0.02} />
            </linearGradient>
          </defs>
          <CartesianGrid strokeDasharray="3 3" stroke={theme.grid} vertical={false} />
          <XAxis dataKey="label" stroke={theme.axis} tick={{ fontSize: 11, fill: theme.axis }} tickLine={false} axisLine={false} minTickGap={16} />
          <YAxis stroke={theme.axis} tick={{ fontSize: 11, fill: theme.axis }} tickLine={false} axisLine={false} width={48} tickFormatter={(value: number) => formatNumber(value)} />
          <Tooltip
            contentStyle={theme.tooltipContentStyle}
            itemStyle={theme.tooltipItemStyle}
            labelStyle={theme.tooltipLabelStyle}
            labelFormatter={(_, payload) => (payload[0]?.payload as { tooltipLabel?: string } | undefined)?.tooltipLabel ?? ''}
            formatter={(value) => [formatNumber(typeof value === 'number' ? value : Number(value)), metric === 'backlinks' ? 'Backlinks' : 'Referring domains']}
          />
          <Area type="monotone" dataKey="value" stroke={color} fill={`url(#fill-${metric})`} strokeWidth={2} connectNulls={false} isAnimationActive={false} />
        </AreaChart>
      </ResponsiveContainer>
    </ChartCard>
  );
}