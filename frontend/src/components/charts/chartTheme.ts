import { useMemo } from 'react';
import { useTheme } from '../../app/providers/ThemeProvider';

const CHART_VARS = ['--chart-1', '--chart-2', '--chart-3', '--chart-4', '--chart-5'] as const;

export interface ChartTheme {
  /** Resolved chart palette (chart-1 … chart-5), in order. */
  colors: string[];
  /** Grid line color. */
  grid: string;
  /** Axis / tick color. */
  axis: string;
  tooltipContentStyle: {
    backgroundColor: string;
    border: string;
    borderRadius: number;
    fontSize: number;
    color: string;
  };
  tooltipItemStyle: { color: string };
  tooltipLabelStyle: { color: string };
}

/**
 * Reads the computed design tokens so Recharts receives real colors and can
 * re-read them whenever the theme changes (`themeVersion`).
 */
export function useThemeColors(): ChartTheme {
  const { themeVersion } = useTheme();

  return useMemo(() => {
    const styles = window.getComputedStyle(document.documentElement);
    const read = (name: string): string => styles.getPropertyValue(name).trim();

    const colors = CHART_VARS.map((key) => read(key) || `var(${key})`);
    const grid = read('--border') || 'var(--border)';
    const axis = read('--text-secondary') || 'var(--text-secondary)';
    const text = read('--text') || 'var(--text)';
    const card = read('--card') || 'var(--card)';

    return {
      colors,
      grid,
      axis,
      tooltipContentStyle: {
        backgroundColor: card,
        border: `1px solid ${grid}`,
        borderRadius: 8,
        fontSize: 12,
        color: text,
      },
      tooltipItemStyle: { color: text },
      tooltipLabelStyle: { color: axis },
    };
    // `themeVersion` intentionally invalidates the memo on theme changes.
    // eslint-disable-next-line react-state/exhaustive-deps
  }, [themeVersion]);
}

/** Picks a palette color by index, wrapping around the five-slot palette. */
export function colorAt(theme: ChartTheme, index: number): string {
  const color = theme.colors[index % theme.colors.length];
  return color ?? theme.colors[0] ?? 'currentColor';
}
