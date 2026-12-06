import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { colorAt, useThemeColors } from './chartTheme';

export interface SeveritySeriesKey {
  /** Property name on each row. */
  key: string;
  label: string;
  /** Palette index (chart-1 … chart-5). */
  colorIndex: number;
}

export type SeverityBreakdownRow = { label: string } & Record<string, string | number | null>;

interface SeverityBreakdownChartProps {
  rows: SeverityBreakdownRow[];
  keys: SeveritySeriesKey[];
  /** Stack the series into one bar per row instead of grouping them. */
  stacked?: boolean;
  /** Render horizontal bars (useful for long category labels). */
  layout?: 'horizontal' | 'vertical';
}

/** Generic severity / check-breakdown bar chart (stacked or grouped). */
export function SeverityBreakdownChart({
  rows,
  keys,
  stacked = false,
  layout = 'vertical',
}: SeverityBreakdownChartProps): JSX.Element {
  const theme = useThemeColors();
  const isHorizontal = layout === 'horizontal';

  return (
    <ResponsiveContainer width="100%" height="100%">
      <BarChart
        data={rows}
        layout={isHorizontal ? 'vertical' : 'horizontal'}
        margin={{ top: 8, right: 16, bottom: 0, left: isHorizontal ? 8 : 0 }}
      >
        <CartesianGrid strokeDasharray="3 3" stroke={theme.grid} vertical={isHorizontal} horizontal={!isHorizontal} />
        {isHorizontal ? (
          <>
            <XAxis
              type="number"
              allowDecimals={false}
              stroke={theme.axis}
              tick={{ fontSize: 12, fill: theme.axis }}
              tickLine={false}
              axisLine={false}
            />
            <YAxis
              type="category"
              dataKey="label"
              stroke={theme.axis}
              tick={{ fontSize: 12, fill: theme.axis }}
              tickLine={false}
              axisLine={false}
              width={120}
            />
          </>
        ) : (
          <>
            <XAxis
              dataKey="label"
              stroke={theme.axis}
              tick={{ fontSize: 12, fill: theme.axis }}
              tickLine={false}
              axisLine={false}
            />
            <YAxis
              allowDecimals={false}
              stroke={theme.axis}
              tick={{ fontSize: 12, fill: theme.axis }}
              tickLine={false}
              axisLine={false}
              width={36}
            />
          </>
        )}
        <Tooltip
          cursor={{ fill: theme.grid, opacity: 0.35 }}
          contentStyle={theme.tooltipContentStyle}
          itemStyle={theme.tooltipItemStyle}
          labelStyle={theme.tooltipLabelStyle}
        />
        <Legend wrapperStyle={{ fontSize: 12, color: theme.axis }} />
        {keys.map((key) => (
          <Bar
            key={key.key}
            dataKey={key.key}
            name={key.label}
            stackId={stacked ? 'stack' : undefined}
            fill={colorAt(theme, key.colorIndex)}
            radius={stacked ? 0 : [3, 3, 0, 0]}
            isAnimationActive={false}
          />
        ))}
      </BarChart>
    </ResponsiveContainer>
  );
}
