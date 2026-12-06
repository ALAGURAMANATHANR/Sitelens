import {
  CartesianGrid,
  Legend,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { formatDate, formatDateTime } from '../../utils/format';
import { colorAt, useThemeColors } from './chartTheme';

export interface RankHistoryPoint {
  checkedAt: string;
  /** Series identity — e.g. the keyword text, or a single label for one line. */
  seriesKey: string;
  /** `null` means "not found" and produces a real gap in the line. */
  position: number | null;
}

interface RankHistoryChartProps {
  points: RankHistoryPoint[];
  showLegend?: boolean;
}

/**
 * SERP position over time, one line per series, ranked top-first.
 * `position === null` (not found in the checked depth) breaks the line instead
 * of plotting a misleading zero.
 */
export function RankHistoryChart({ points, showLegend = true }: RankHistoryChartProps): JSX.Element {
  const theme = useThemeColors();

  const seriesKeys: string[] = [];
  for (const point of points) {
    if (!seriesKeys.includes(point.seriesKey)) seriesKeys.push(point.seriesKey);
  }

  const rowMap = new Map<string, Record<string, string | number | null>>();
  for (const point of points) {
    let row = rowMap.get(point.checkedAt);
    if (!row) {
      row = {
        label: formatDate(point.checkedAt),
        tooltipLabel: formatDateTime(point.checkedAt),
      };
      rowMap.set(point.checkedAt, row);
    }
    row[point.seriesKey] = point.position;
  }

  const rows = Array.from(rowMap.entries())
    .sort(([a], [b]) => (a < b ? -1 : a > b ? 1 : 0))
    .map(([, row]) => row);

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
          reversed
          domain={[1, 'dataMax']}
          allowDecimals={false}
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
          formatter={(value) =>
            value === null || value === undefined || value === '' ? 'Not found' : `#${value}`
          }
        />
        {showLegend && seriesKeys.length > 1 && <Legend wrapperStyle={{ fontSize: 12, color: theme.axis }} />}
        {seriesKeys.map((key, index) => (
          <Line
            key={key}
            type="monotone"
            dataKey={key}
            name={key}
            stroke={colorAt(theme, index)}
            strokeWidth={2}
            dot={{ r: 2 }}
            activeDot={{ r: 4 }}
            connectNulls={false}
            isAnimationActive={false}
          />
        ))}
      </LineChart>
    </ResponsiveContainer>
  );
}
