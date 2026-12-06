import { BadgeDollarSign, ExternalLink, Info, TrendingUp } from 'lucide-react';
import { Link } from 'react-router-dom';
import type { ReaAnalytics } from '../../types/api';
import { Badge } from '../ui/badge';
import { buttonVariants } from '../ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '../ui/card';
import { cn } from '../../utils/utils';

function formatCurrency(value: number): string {
  return new Intl.NumberFormat('en-US', {
    style: 'currency',
    currency: 'USD',
    maximumFractionDigits: 0,
  }).format(value);
}

const CONFIDENCE_VARIANT = {
  high: 'success',
  medium: 'warning',
  low: 'danger',
} as const;

export interface ReaValuationCardProps {
  rea?: ReaAnalytics | null;
  className?: string;
}

/**
 * Indicative domain valuation. The card never presents a modelled range as an
 * appraisal or hides why a valuation is unavailable.
 */
export function ReaValuationCard({ rea, className }: ReaValuationCardProps): JSX.Element {
  const valuation = rea?.valuation ?? null;

  if (!valuation) {
    return (
      <Card className={cn('overflow-hidden', className)}>
        <CardHeader>
          <div className="flex flex-wrap items-center gap-2">
            <CardTitle className="flex items-center gap-2">
              <BadgeDollarSign className="h-4 w-4 text-primary" aria-hidden="true" />
              REA commercial valuation
            </CardTitle>
            <Badge variant="outline">Unavailable</Badge>
          </div>
          <CardDescription>
            Modelled USD range from domain authority inputs. No value is invented when inputs are missing.
          </CardDescription>
        </CardHeader>
        <CardContent className="space-y-3">
          <p className="text-sm text-muted">
            {rea?.valuationReason ??
              'This stored report predates REA analytics. Run a new audit or domain-authority check to populate the valuation inputs.'}
          </p>
          <Link to="/backlinks" className={buttonVariants({ variant: 'secondary', size: 'sm' })}>
            <TrendingUp className="h-3.5 w-3.5" aria-hidden="true" />
            Check domain authority
          </Link>
        </CardContent>
      </Card>
    );
  }

  return (
    <Card className={cn('overflow-hidden', className)}>
      <div className="h-1 w-full bg-brand-gradient" aria-hidden="true" />
      <CardHeader className="flex-row items-start justify-between gap-4 space-y-0">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <CardTitle className="flex items-center gap-2">
              <BadgeDollarSign className="h-4 w-4 text-primary" aria-hidden="true" />
              REA commercial valuation
            </CardTitle>
            <Badge variant="primary">Model estimate</Badge>
            <Badge variant={CONFIDENCE_VARIANT[valuation.confidence]}>
              {valuation.confidence} confidence
            </Badge>
          </div>
          <CardDescription className="mt-1 break-words">
            {valuation.domain ?? rea?.domain ?? 'This domain'} · indicative USD range, not an appraisal
          </CardDescription>
        </div>
      </CardHeader>
      <CardContent className="space-y-5">
        <div className="rounded-2xl border border-border bg-surface/70 p-5">
          <p className="text-[0.68rem] font-semibold uppercase tracking-[0.16em] text-muted">
            Indicative midpoint
          </p>
          <p className="mt-1 text-3xl font-semibold tracking-tight text-foreground">
            {formatCurrency(valuation.mid)}
          </p>
          <p className="mt-1 text-sm text-muted">
            Range {formatCurrency(valuation.low)} – {formatCurrency(valuation.high)}
          </p>
          <p className="mt-3 text-xs leading-5 text-muted">
            Confidence {valuation.confidenceScore}/100. Wider ranges mean weaker or partial provider coverage.
          </p>
        </div>

        <div className="grid gap-2 sm:grid-cols-2">
          {valuation.drivers.map((driver) => (
            <div key={driver.key} className="rounded-xl border border-border bg-card p-3">
              <div className="flex items-start justify-between gap-2">
                <p className="text-xs font-medium text-muted">{driver.label}</p>
                <span className="text-xs font-semibold text-foreground">{driver.value}</span>
              </div>
              <p className="mt-1 text-[0.68rem] leading-4 text-muted">{driver.detail}</p>
            </div>
          ))}
        </div>

        <div className="rounded-xl border border-border bg-surface/50 p-4 text-xs leading-5 text-muted">
          <p className="flex items-start gap-2">
            <Info className="mt-0.5 h-3.5 w-3.5 shrink-0 text-primary" aria-hidden="true" />
            <span>{valuation.methodology}</span>
          </p>
        </div>

        <details className="rounded-xl border border-border bg-card p-4 text-xs text-muted">
          <summary className="cursor-pointer font-medium text-foreground">
            Model limitations and provenance
          </summary>
          <ul className="mt-3 space-y-1.5">
            {Array.from(new Set([...valuation.limitations, ...(rea?.limitations ?? [])])).map(
              (limitation) => (
                <li key={limitation} className="flex gap-2">
                  <span className="mt-1 h-1 w-1 shrink-0 rounded-full bg-primary" aria-hidden="true" />
                  {limitation}
                </li>
              ),
            )}
          </ul>
          <p className="mt-3 text-[0.68rem]">
            Input snapshot: {new Date(valuation.asOf).toLocaleString()} ·{' '}
            <Link to="/backlinks" className="inline-flex items-center gap-1 font-medium text-primary hover:underline">
              Refresh domain metrics
              <ExternalLink className="h-3 w-3" aria-hidden="true" />
            </Link>
          </p>
        </details>
      </CardContent>
    </Card>
  );
}
