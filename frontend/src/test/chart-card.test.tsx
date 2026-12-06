import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { ChartCard } from '../components/charts/ChartCard';

describe('ChartCard', () => {
  it('shows a friendly empty state instead of rendering the chart', () => {
    render(
      <ChartCard title="SEO score trend" isEmpty emptyTitle="No audits to chart">
        <div data-testid="chart">chart</div>
      </ChartCard>,
    );

    expect(screen.getByText('No audits to chart')).toBeInTheDocument();
    expect(screen.queryByTestId('chart')).not.toBeInTheDocument();
  });

  it('renders the chart once data exists', () => {
    render(
      <ChartCard title="SEO score trend" isEmpty={false}>
        <div data-testid="chart">chart</div>
      </ChartCard>,
    );

    expect(screen.getByTestId('chart')).toBeInTheDocument();
  });

  it('hides the chart while loading', () => {
    render(
      <ChartCard title="SEO score trend" isLoading>
        <div data-testid="chart">chart</div>
      </ChartCard>,
    );

    expect(screen.queryByTestId('chart')).not.toBeInTheDocument();
  });
});
