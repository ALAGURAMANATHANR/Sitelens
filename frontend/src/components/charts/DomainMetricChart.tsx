import {
  CartesianGrid,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import type { DomainHistoryPoint } from '../../types/api';
import { formatDate, formatDateTime, formatNumber } from '../../utils/format';
import { colorAt, useThemeColors } from './chartTheme';

export type DomainMetricKey = 'domainRank' | 'referringDomains' | 'backlinks';

interface DomainMetricChartProps {
  data: DomainHistoryPoint[];
  metric: DomainMetricKey;
  colorIndex?: number;
}

const METRIC_LABELS: Record<DomainMetricKey, string> = {
  domainRank: 'Domain Rank',
  referringDomains: 'Referring domains',
  backlinks: 'Backlinks',
};

/** Provider metric history over time (null values produce real gaps). */
export function DomainMetricChart({ data, metric, colorIndex = 0 }: DomainMetricChartProps): JSX.Element {
  const theme = useThemeColors();

  const rows = data.map((point) => ({
    label: formatDate(point.recordedAt),
    tooltipLabel: formatDateTime(point.recordedAt),
    value: point[metric],
  }));

  return (
    <ResponsiveContainer width="100%" height="100%">
      <LineChart data={rows} margin={{ top: 8, right: 12, bottom: 0, left: 0 }}>
        <CartesianGrid strokeDasharray="3 3" stroke={theme.grid} vertical={false} />
        <XAxis
          dataKey="label"
          stroke={theme.axis}
          tick={{ fontSize: 12, fill: theme.axis }}
          tickLine={false}
          axisLine={false}
          minTickGap={16}
        />
        <YAxis
          stroke={theme.axis}
          tick={{ fontSize: 12, fill: theme.axis }}
          tickLine={false}
          axisLine={false}
          width={44}
          tickFormatter={(value: number) => formatNumber(value)}
        />
        <Tooltip
          contentStyle={theme.tooltipContentStyle}
          itemStyle={theme.tooltipItemStyle}
          labelStyle={theme.tooltipLabelStyle}
          labelFormatter={(_, payload) => {
            const first = payload[0]?.payload as { tooltipLabel?: string } | undefined;
            return first?.tooltipLabel ?? '';
          }}
          formatter={(value) => {
            const numeric = typeof value === 'number' ? value : Number(value);
            return [formatNumber(Number.isNaN(numeric) ? null : numeric), METRIC_LABELS[metric]];
          }}
        />
        <Line
          type="monotone"
          dataKey="value"
          name={METRIC_LABELS[metric]}
          stroke={colorAt(theme, colorIndex)}
          strokeWidth={2}
          dot={{ r: 2 }}
          activeDot={{ r: 4 }}
          connectNulls={false}
          isAnimationActive={false}
        />
      </LineChart>
    </ResponsiveContainer>
  );
}
