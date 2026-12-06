import {
  CartesianGrid,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { formatDate, formatDateTime } from '../../utils/format';
import { colorAt, useThemeColors } from './chartTheme';

export interface ScoreTrendDatum {
  checkedAt: string;
  seoScore: number;
}

interface ScoreTrendChartProps {
  data: ScoreTrendDatum[];
  colorIndex?: number;
}

/** SEO score over time across audits (0–100). */
export function ScoreTrendChart({ data, colorIndex = 0 }: ScoreTrendChartProps): JSX.Element {
  const theme = useThemeColors();

  const rows = data.map((point) => ({
    label: formatDate(point.checkedAt),
    tooltipLabel: formatDateTime(point.checkedAt),
    score: point.seoScore,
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
          domain={[0, 100]}
          stroke={theme.axis}
          tick={{ fontSize: 12, fill: theme.axis }}
          tickLine={false}
          axisLine={false}
          width={36}
        />
        <Tooltip
          contentStyle={theme.tooltipContentStyle}
          itemStyle={theme.tooltipItemStyle}
          labelStyle={theme.tooltipLabelStyle}
          labelFormatter={(_, payload) => {
            const first = payload[0]?.payload as { tooltipLabel?: string } | undefined;
            return first?.tooltipLabel ?? '';
          }}
        />
        <Line
          type="monotone"
          dataKey="score"
          name="SEO score"
          stroke={colorAt(theme, colorIndex)}
          strokeWidth={2}
          dot={{ r: 2 }}
          activeDot={{ r: 4 }}
          isAnimationActive={false}
        />
      </LineChart>
    </ResponsiveContainer>
  );
}
