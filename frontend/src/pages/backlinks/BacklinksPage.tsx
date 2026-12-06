import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { Search, ShieldCheck } from 'lucide-react';
import { api } from '../../services/api/endpoints';
import { ApiError, toApiError } from '../../services/api/errors';
import { normalizeDomain, validateDomain } from '../../utils/validation';
import { useShell } from '../../components/layout/AppShell';
import { PageHeader } from '../../components/layout/PageHeader';
import { MetricTile } from '../../components/common/MetricTile';
import { ProviderNotice, missingPropertiesFromError } from '../../components/common/ProviderNotice';
import { ScoreRing } from '../../components/common/ScoreRing';
import { ReaLocationCard } from '../../components/rea/ReaLocationCard';
import { ReaValuationCard } from '../../components/rea/ReaValuationCard';
import { Badge } from '../../components/ui/badge';
import { Button, buttonVariants } from '../../components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '../../components/ui/card';
import { ErrorState } from '../../components/ui/error-state';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { Skeleton } from '../../components/ui/skeleton';
import { formatDateTime, formatNumber, formatRelativeTime } from '../../utils/format';
import { activeDomainProvider, missingProviderProperties } from '../../utils/providers';
import type { DomainRatingResponse } from '../../types/api';
import { DomainHistoryChart } from './components/DomainHistoryChart';
import { BacklinkAnalyticsCharts } from './components/BacklinkAnalyticsCharts';
import { LOCATION_OPTIONS } from '../../utils/locations';

type ResultState =
  | { status: 'idle' }
  | { status: 'loading' }
  | { status: 'success'; data: DomainRatingResponse }
  | { status: 'error'; error: ApiError };

export function BacklinksPage(): JSX.Element {
  const { providers } = useShell();
  const [domain, setDomain] = useState('');
  const [locationCode, setLocationCode] = useState('worldwide');
  const [fieldError, setFieldError] = useState<string | null>(null);
  const [result, setResult] = useState<ResultState>({ status: 'idle' });

  const provider = activeDomainProvider(providers.data);

  const onSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const validationMessage = validateDomain(domain);
    setFieldError(validationMessage);
    if (validationMessage) return;
    await runLookup(normalizeDomain(domain));
  };

  const runLookup = async (normalizedDomain: string) => {
    setResult({ status: 'loading' });
    try {
      const data = await api.domainRating({ domain: normalizedDomain });
      setResult({ status: 'success', data });
    } catch (error) {
      setResult({ status: 'error', error: toApiError(error) });
    }
  };

  const notConfigured =
    (result.status === 'error' && result.error.code === 'PROVIDER_NOT_CONFIGURED') ||
    (provider !== null && !provider.configured);

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Backlinks"
        title="Domain authority"
        description="Provider-backed authority metrics and recorded history. The 0–100 Domain Rank is the provider's metric, not Ahrefs DR or Moz Domain Authority. Measured values are attributed to DataForSEO; OpenAI values are clearly labeled estimates."
        actions={
          <Link to="/rank-checker" className={buttonVariants({ variant: 'secondary' })}>
            <ShieldCheck aria-hidden="true" className="h-4 w-4" />
            Rank Tracker
          </Link>
        }
      />

      {notConfigured && (
        <ProviderNotice
          providerName={provider?.status.displayName ?? 'OpenAI'}
          reason={provider?.status.reason ?? null}
          missingProperties={
            result.status === 'error'
              ? missingPropertiesFromError(result.error)
              : missingProviderProperties(provider)
          }
        />
      )}

      <Card>
        <CardHeader>
          <CardTitle>Domain overview</CardTitle>
          <p className="text-sm text-muted">Analyze a root domain, subdomain, or URL. Authority metrics are global; location is context for location-based tools.</p>
        </CardHeader>
        <CardContent>
          <form onSubmit={onSubmit} noValidate className="space-y-4">
            <div>
              <Label htmlFor="domain-input">Website</Label>
              <div className="flex flex-col gap-2 sm:flex-row">
                <div className="relative flex-1">
                  <Search
                    aria-hidden="true"
                    className="pointer-events-none absolute left-2.5 top-1/2 h-4 w-4 -translate-y-1/2 text-muted"
                  />
                  <Input
                    id="domain-input"
                    name="domain"
                    placeholder="example.com, shop.example.com, or a URL"
                    className="pl-8"
                    value={domain}
                    invalid={fieldError !== null}
                    aria-describedby={fieldError ? 'domain-error' : undefined}
                    onChange={(event) => {
                      setDomain(event.target.value);
                      if (fieldError) setFieldError(null);
                    }}
                  />
                </div>
                <select
                  aria-label="Analysis location"
                  value={locationCode}
                  onChange={(event) => setLocationCode(event.target.value)}
                  className="h-10 rounded-lg border border-border bg-background px-3 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary/40"
                >
                  <option value="worldwide">Worldwide</option>
                  {LOCATION_OPTIONS.map((option) => <option key={option.code} value={option.code}>{option.name}</option>)}
                </select>
                <Button type="submit" variant="brand" loading={result.status === 'loading'} className="h-10">
                  {result.status === 'loading' ? 'Analyzing…' : 'Analyze domain'}
                </Button>
              </div>
              {locationCode !== 'worldwide' && <p className="mt-1.5 text-xs text-muted">Selected location applies to location-based tools; domain authority remains global.</p>}
              {fieldError && (
                <p id="domain-error" role="alert" className="mt-1.5 text-sm text-danger">
                  {fieldError}
                </p>
              )}
            </div>
          </form>
        </CardContent>
      </Card>

      {result.status === 'loading' && (
        <div className="space-y-6">
          <Skeleton className="h-72 w-full rounded-lg" />
          <Skeleton className="h-72 w-full rounded-lg" />
        </div>
      )}

      {result.status === 'error' && result.error.code !== 'PROVIDER_NOT_CONFIGURED' && (
        <ErrorState error={result.error} onRetry={() => void runLookup(normalizeDomain(domain))} />
      )}

      {(result.status === 'success' || notConfigured) && (
        <div className="space-y-6">
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6">
            {result.status === 'success' ? (
              <>
                <MetricTile label="Referring domains" value={result.data.metrics.referringDomains === null ? null : formatNumber(result.data.metrics.referringDomains)} />
                <MetricTile label="Total backlinks" value={result.data.metrics.backlinks === null ? null : formatNumber(result.data.metrics.backlinks)} />
              </>
            ) : (
              <>
                <UnavailableMetric label="Referring domains" />
                <UnavailableMetric label="Total backlinks" />
              </>
            )}
            <UnavailableMetric label="Monthly visits" />
            <UnavailableMetric label="Organic traffic" />
            <UnavailableMetric label="Outbound domains" />
            <UnavailableMetric label="Toxicity score" />
          </div>
          {result.status === 'success' && (
          <>
          <Card>
            <CardHeader className="flex-row items-start justify-between gap-4 space-y-0">
              <div className="space-y-1">
                <div className="flex flex-wrap items-center gap-2">
                  <CardTitle>Authority snapshot</CardTitle>
                  <Badge variant={result.data.source === 'openai-estimate' ? 'neutral' : 'success'}>
                    {result.data.source === 'openai-estimate' ? 'Estimated' : 'Measured'}
                  </Badge>
                  <Badge variant={result.data.freshness === 'live' ? 'success' : 'neutral'}>
                    {result.data.freshness === 'live' ? 'Live' : 'Cached'}
                  </Badge>
                </div>
                <p className="break-words text-sm text-muted">{result.data.domain}</p>
              </div>
              <span className="shrink-0 text-xs text-muted" title={result.data.fetchedAt}>
                {formatRelativeTime(result.data.fetchedAt)}
              </span>
            </CardHeader>
            <CardContent>
              <div className="grid gap-6 lg:grid-cols-[16rem_minmax(0,1fr)]">
                <div className="flex flex-col items-center justify-center gap-2 rounded-lg border border-border bg-surface p-6">
                  <ScoreRing
                    score={result.data.metrics.domainRank}
                    size={160}
                    label={result.data.metricName}
                  />
                  <p className="text-center text-sm font-medium text-foreground">
                    {result.data.metricName}
                  </p>
                  <p className="text-center text-xs text-muted">
                    {result.data.provider} / {result.data.source === 'openai-estimate' ? 'estimate' : 'measured'}
                  </p>
                </div>

                <div className="space-y-4">
                  <div className="grid gap-4 sm:grid-cols-3">
                    <MetricTile
                      label="Referring domains"
                      value={
                        result.data.metrics.referringDomains === null
                          ? null
                          : formatNumber(result.data.metrics.referringDomains)
                      }
                    />
                    <MetricTile
                      label="Backlinks"
                      value={
                        result.data.metrics.backlinks === null
                          ? null
                          : formatNumber(result.data.metrics.backlinks)
                      }
                    />
                    <MetricTile
                      label="Referring pages"
                      value={
                        result.data.metrics.referringPages === null
                          ? null
                          : formatNumber(result.data.metrics.referringPages)
                      }
                    />
                  </div>
                  <p className="text-xs text-muted">Fetched {formatDateTime(result.data.fetchedAt)}</p>

                  {result.data.notes.length > 0 && (
                    <ul className="list-disc space-y-1 rounded border border-border bg-surface p-3 pl-7 text-sm text-muted">
                      {result.data.notes.map((note) => (
                        <li key={note}>{note}</li>
                      ))}
                    </ul>
                  )}
                </div>
              </div>
            </CardContent>
          </Card>

          <ReaValuationCard rea={result.data.rea} />
          <ReaLocationCard rea={result.data.rea} />

          <BacklinkAnalyticsCharts result={result.data} />

          <DomainHistoryChart
            history={result.data.history}
            metricName={result.data.metricName}
            isLoading={false}
          />
          </>
          )}
        </div>
      )}
    </div>
  );
}

function UnavailableMetric({ label }: { label: string }): JSX.Element {
  return (
    <div className="rounded-xl border border-border bg-surface p-3 shadow-[0_2px_10px_rgba(0,0,0,0.04)]">
      <p className="text-xs font-medium text-muted">{label}</p>
      <p className="mt-1 text-lg font-semibold text-foreground">Unavailable</p>
      <p className="mt-0.5 text-[0.68rem] text-muted">Not provided by connected source</p>
    </div>
  );
}
