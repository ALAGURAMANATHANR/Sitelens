import { ExternalLink } from 'lucide-react';
import { Link } from 'react-router-dom';
import type { DomainSummary } from '../../types/api';
import { MetricTile } from '../../components/common/MetricTile';
import { ProviderNotice } from '../../components/common/ProviderNotice';
import { Badge } from '../../components/ui/badge';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '../../components/ui/card';
import { Skeleton } from '../../components/ui/skeleton';
import { buttonVariants } from '../../components/ui/button';
import { formatNumber, formatRelativeTime } from '../../utils/format';

export interface DomainMetricsCardProps {
  summary: DomainSummary | null;
  isLoading: boolean;
}

/**
 * Domain metrics summary. When the provider is not configured this renders a
 * configuration notice instead of fabricated numbers.
 */
export function DomainMetricsCard({ summary, isLoading }: DomainMetricsCardProps): JSX.Element {
  if (isLoading) {
    return (
      <Card>
        <CardHeader>
          <CardTitle>Domain metrics</CardTitle>
        </CardHeader>
        <CardContent className="space-y-3">
          <Skeleton className="h-20 w-full" />
          <Skeleton className="h-20 w-full" />
        </CardContent>
      </Card>
    );
  }

  if (!summary) {
    return (
      <Card>
        <CardHeader>
          <CardTitle>Domain metrics</CardTitle>
        </CardHeader>
        <CardContent>
          <p className="text-sm text-muted">No domain metrics available.</p>
        </CardContent>
      </Card>
    );
  }

  if (!summary.configured) {
    return (
      <Card>
        <CardHeader>
          <CardTitle>Domain metrics</CardTitle>
          <CardDescription>
            {summary.provider} · {summary.metricName}
          </CardDescription>
        </CardHeader>
        <CardContent>
          <ProviderNotice providerName={summary.provider}>
            {summary.source === 'openai-estimate' ? (
              <p className="mt-2">
                Set <span className="font-mono text-xs">OPENAI_API_KEY</span> on the backend to enable
                estimated domain metrics. OpenAI cannot measure backlink counts.
              </p>
            ) : (
              <p className="mt-2">
                Set <span className="font-mono text-xs">DATAFORSEO_LOGIN</span> and{' '}
                <span className="font-mono text-xs">DATAFORSEO_PASSWORD</span> on the backend to enable
                measured domain metrics.
              </p>
            )}
          </ProviderNotice>
        </CardContent>
      </Card>
    );
  }

  return (
    <Card>
      <CardHeader className="flex-row items-start justify-between gap-4 space-y-0">
        <div className="space-y-1">
          <div className="flex flex-wrap items-center gap-2">
            <CardTitle>Domain metrics</CardTitle>
            {summary.source === 'openai-estimate' && <Badge variant="neutral">Estimated</Badge>}
          </div>
          <CardDescription>
            {summary.provider} · {summary.metricName}
            {summary.domain ? ` · ${summary.domain}` : ''}
          </CardDescription>
        </div>
        <Link to="/backlinks" className={buttonVariants({ variant: 'secondary', size: 'sm' })}>
          <ExternalLink aria-hidden="true" className="h-3.5 w-3.5" />
          Open
        </Link>
      </CardHeader>
      <CardContent className="space-y-3">
        <div className="grid gap-3 sm:grid-cols-3">
          <MetricTile label={summary.metricName} value={summary.domainRank === null ? null : formatNumber(summary.domainRank)} />
          <MetricTile
            label="Referring domains"
            value={summary.referringDomains === null ? null : formatNumber(summary.referringDomains)}
          />
          <MetricTile label="Backlinks" value={summary.backlinks === null ? null : formatNumber(summary.backlinks)} />
        </div>
        <p className="text-xs text-muted">
          {summary.lastUpdated ? `Last updated ${formatRelativeTime(summary.lastUpdated)}` : 'No snapshot recorded yet.'}
        </p>
      </CardContent>
    </Card>
  );
}
