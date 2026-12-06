import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { ExternalLink, Search, ShieldCheck } from 'lucide-react';
import { api } from '../../services/api/endpoints';
import { ApiError, isAbortError, toApiError } from '../../services/api/errors';
import { waitForKeywordCheck } from '../../services/api/keywordJobs';
import { AuthGatekeeperMeter, useAuthGatekeeper } from '../../components/gate/AuthGatekeeper';
import { normalizeDomain, validateDomain, validateKeyword } from '../../utils/validation';
import { useAsync } from '../../state/useAsync';
import { usePageRefresh, useShell } from '../../components/layout/AppShell';
import { PageHeader } from '../../components/layout/PageHeader';
import { ProviderNotice, missingPropertiesFromError } from '../../components/common/ProviderNotice';
import { ChartCard } from '../../components/charts/ChartCard';
import { RankHistoryChart } from '../../components/charts/RankHistoryChart';
import { Alert } from '../../components/ui/alert';
import { Badge } from '../../components/ui/badge';
import { Button, buttonVariants } from '../../components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '../../components/ui/card';
import { ErrorState } from '../../components/ui/error-state';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { Select } from '../../components/ui/select';
import { formatDateTime, formatNumber } from '../../utils/format';
import {
  deviceFor,
  LANGUAGE_OPTIONS,
  LOCATION_OPTIONS,
  locationCodeFor,
} from '../../utils/locations';
import { activeDataProvider, missingProviderProperties } from '../../utils/providers';
import type { Device, KeywordRankRequest, KeywordRankResponse } from '../../types/api';
import { PositionHistoryTable } from './components/PositionHistoryTable';
import { SerpFeatureBadges } from './components/SerpFeatureBadges';

interface FieldErrors {
  keyword?: string;
  domain?: string;
}

function changeBadge(change: number | null): JSX.Element | null {
  if (change === null) return null;
  if (change > 0) {
    return <Badge variant="success">Up {change} position{change === 1 ? '' : 's'}</Badge>;
  }
  if (change < 0) {
    return <Badge variant="danger">Down {Math.abs(change)} position{change === -1 ? '' : 's'}</Badge>;
  }
  return <Badge variant="neutral">No position change</Badge>;
}

/**
 * Inline history replaces the removed standalone tracker/detail pages. It reads the
 * persisted observations for this exact keyword identity and refreshes after each check.
 */
function RankHistorySection({
  keywordKey,
  checkedAt,
}: {
  keywordKey: string;
  checkedAt: string;
}): JSX.Element {
  const { status, data, error, refresh } = useAsync(
    (signal) => api.keywordHistory(keywordKey, signal),
    [keywordKey, checkedAt],
  );
  usePageRefresh(refresh);

  const entries = data?.entries ?? [];
  const points = entries.map((entry) => ({
    checkedAt: entry.checkedAt,
    seriesKey: data?.keyword ?? 'Position',
    position: entry.position,
  }));

  return (
    <>
      <ChartCard
        title="Ranking history"
        description="Stored positions for this exact keyword, market, language and device. Gaps mean the domain was not found in the checked depth."
        isLoading={status === 'loading' && data === null}
        error={data === null ? error : null}
        onRetry={refresh}
        isEmpty={points.length === 0}
        emptyTitle="No history yet"
        emptyDescription="This check was stored, but no history entries were returned."
        height={240}
      >
        <RankHistoryChart points={points} showLegend={false} />
      </ChartCard>

      {entries.length > 0 && (
        <Card>
          <CardHeader>
            <CardTitle>Stored checks</CardTitle>
            <p className="text-sm text-muted">
              Newest first. Each row is one persisted observation for this keyword identity.
            </p>
          </CardHeader>
          <CardContent className="overflow-x-auto">
            <PositionHistoryTable entries={entries} />
          </CardContent>
        </Card>
      )}
    </>
  );
}

export function RankCheckerPage(): JSX.Element {
  const { providers } = useShell();
  const [searchParams] = useSearchParams();
  const [keyword, setKeyword] = useState(() => searchParams.get('input') ?? searchParams.get('keyword') ?? '');
  const [domain, setDomain] = useState(() => searchParams.get('domain') ?? '');
  const [locationCode, setLocationCode] = useState(() => locationCodeFor(searchParams.get('country')));
  const [languageCode, setLanguageCode] = useState(() => searchParams.get('language') ?? 'en');
  const [device, setDevice] = useState<Device>(() => deviceFor(searchParams.get('device')));
  const [errors, setErrors] = useState<FieldErrors>({});
  const [serverError, setServerError] = useState<ApiError | null>(null);
  const [result, setResult] = useState<KeywordRankResponse | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const controllerRef = useRef<AbortController | null>(null);
  const { gate } = useAuthGatekeeper();

  useEffect(() => () => controllerRef.current?.abort(), []);

  const provider = activeDataProvider(providers.data);
  const notConfigured = provider !== null && !provider.configured;
  const configError = serverError?.code === 'PROVIDER_NOT_CONFIGURED' ? serverError : null;

  const runCheck = async (payload: KeywordRankRequest) => {
    const allowed = await gate(async () => {
      controllerRef.current?.abort();
      const controller = new AbortController();
      controllerRef.current = controller;
      setSubmitting(true);
      setServerError(null);
      try {
        const submitted = await api.checkKeywordNow(payload, controller.signal);
        const checked = await waitForKeywordCheck(submitted, { signal: controller.signal });
        if (controller.signal.aborted) return;
        setResult(checked);
      } catch (error) {
        if (isAbortError(error)) return;
        setServerError(toApiError(error));
      } finally {
        if (!controller.signal.aborted) setSubmitting(false);
      }
    });
    if (!allowed) {
      setSubmitting(false);
      setResult(null);
    }
  };

  const onSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const nextErrors: FieldErrors = {};
    const keywordMessage = validateKeyword(keyword);
    const domainMessage = validateDomain(domain);
    if (keywordMessage) nextErrors.keyword = keywordMessage;
    if (domainMessage) nextErrors.domain = domainMessage;
    setErrors(nextErrors);
    if (nextErrors.keyword || nextErrors.domain) return;

    setResult(null);
    await runCheck({
      keyword: keyword.trim(),
      domain: normalizeDomain(domain),
      location: locationCode,
      language: languageCode,
      device,
    });
  };

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Rank Tracker"
        title="Keyword positions"
        description="Check where a domain ranks for one keyword in a chosen market and device. Results come from measured SerpApi or DataForSEO data, are saved locally, and appear in the history below. Never an AI estimate."
        actions={
          <Link to="/backlinks" className={buttonVariants({ variant: 'secondary' })}>
            <ShieldCheck aria-hidden="true" className="h-4 w-4" />
            Backlinks & authority
          </Link>
        }
      />

      {notConfigured || configError ? (
        <ProviderNotice
          providerName={provider?.status.displayName ?? 'Provider'}
          reason={configError ? null : (provider?.status.reason ?? null)}
          missingProperties={
            configError ? missingPropertiesFromError(configError) : missingProviderProperties(provider)
          }
        />
      ) : null}

      <Card>
        <CardHeader>
          <CardTitle>Check a keyword ranking</CardTitle>
          <p className="text-sm text-muted">
            Paste a full URL or a domain. The host is normalized before the lookup and the result is
            stored as a new observation. OpenAI is not used for keyword ranks.
          </p>
        </CardHeader>
        <CardContent>
          <form onSubmit={onSubmit} noValidate className="space-y-4">
            <div className="grid gap-4 sm:grid-cols-2">
              <div>
                <Label htmlFor="rank-keyword">Keyword</Label>
                <div className="relative">
                  <Search
                    aria-hidden="true"
                    className="pointer-events-none absolute left-2.5 top-1/2 h-4 w-4 -translate-y-1/2 text-muted"
                  />
                  <Input
                    id="rank-keyword"
                    name="keyword"
                    placeholder="seo tools"
                    className="pl-8"
                    value={keyword}
                    invalid={Boolean(errors.keyword)}
                    aria-describedby={errors.keyword ? 'rank-keyword-error' : undefined}
                    onChange={(event) => {
                      setKeyword(event.target.value);
                      if (errors.keyword) setErrors((prev) => ({ ...prev, keyword: undefined }));
                    }}
                  />
                </div>
                {errors.keyword && (
                  <p id="rank-keyword-error" role="alert" className="mt-1.5 text-sm text-danger">
                    {errors.keyword}
                  </p>
                )}
              </div>

              <div>
                <Label htmlFor="rank-domain">Target domain or URL</Label>
                <Input
                  id="rank-domain"
                  name="domain"
                  placeholder="https://example.com/page"
                  value={domain}
                  invalid={Boolean(errors.domain)}
                  aria-describedby={errors.domain ? 'rank-domain-error' : undefined}
                  onChange={(event) => {
                    setDomain(event.target.value);
                    if (errors.domain) setErrors((prev) => ({ ...prev, domain: undefined }));
                  }}
                />
                {errors.domain && (
                  <p id="rank-domain-error" role="alert" className="mt-1.5 text-sm text-danger">
                    {errors.domain}
                  </p>
                )}
              </div>
            </div>

            <div className="grid gap-4 sm:grid-cols-3">
              <div>
                <Label htmlFor="rank-location">Market</Label>
                <Select
                  id="rank-location"
                  value={locationCode}
                  onChange={(event) => setLocationCode(event.target.value)}
                >
                  {LOCATION_OPTIONS.map((option) => (
                    <option key={option.code} value={option.code}>
                      {option.country} - {option.name}
                    </option>
                  ))}
                </Select>
              </div>
              <div>
                <Label htmlFor="rank-language">Language</Label>
                <Select
                  id="rank-language"
                  value={languageCode}
                  onChange={(event) => setLanguageCode(event.target.value)}
                >
                  {LANGUAGE_OPTIONS.map((option) => (
                    <option key={option.code} value={option.code}>
                      {option.name} ({option.code})
                    </option>
                  ))}
                </Select>
              </div>
              <div>
                <Label htmlFor="rank-device">Device</Label>
                <Select
                  id="rank-device"
                  value={device}
                  onChange={(event) => setDevice(event.target.value === 'Mobile' ? 'Mobile' : 'Desktop')}
                >
                  <option value="Desktop">Desktop</option>
                  <option value="Mobile">Mobile</option>
                </Select>
              </div>
            </div>

            <div className="flex flex-wrap items-center gap-3">
              <Button type="submit" variant="brand" loading={submitting}>
                {submitting ? 'Checking ranking…' : 'Check ranking'}
              </Button>
              <AuthGatekeeperMeter />
            </div>
          </form>
        </CardContent>
      </Card>

      {serverError && !configError && (
        <ErrorState error={serverError} compact />
      )}

      {result && (
        <>
          <Card>
            <CardHeader className="flex-row items-start justify-between gap-4 space-y-0">
              <div className="min-w-0 space-y-1">
                <div className="flex flex-wrap items-center gap-2">
                  <CardTitle>Ranking result</CardTitle>
                  <Badge variant={result.source === 'openai-estimate' ? 'warning' : 'success'}>
                    {result.source === 'openai-estimate' ? 'Legacy estimate' : 'Measured'}
                  </Badge>
                  <Badge variant={result.freshness === 'live' ? 'success' : 'neutral'}>
                    {result.freshness === 'live' ? 'Live' : 'Cached'}
                  </Badge>
                  {result.fallbackUsed && <Badge variant="warning">Failover</Badge>}
                </div>
                <p className="break-words text-sm text-muted">
                  {result.keyword} <span className="px-1.5">/</span> {result.targetDomain}
                </p>
              </div>
            </CardHeader>
            <CardContent className="space-y-6">
              <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_18rem]">
                <div className="space-y-4">
                  <div>
                    <p className="text-xs font-medium uppercase tracking-wide text-muted">Organic position</p>
                    <div className="mt-1 flex flex-wrap items-end gap-3">
                      {result.found && result.position !== null ? (
                        <p className="text-5xl font-semibold tabular-nums text-foreground">#{result.position}</p>
                      ) : (
                        <p className="text-3xl font-semibold text-foreground">Not found</p>
                      )}
                      {changeBadge(result.change)}
                    </div>
                    <p className="mt-2 text-sm text-muted">{result.positionLabel}</p>
                    {result.previousPosition !== null && (
                      <p className="mt-1 text-xs text-muted">
                        Previous check: #{result.previousPosition}
                      </p>
                    )}
                    {result.source === 'openai-estimate' && (
                      <p className="mt-2 text-xs text-muted">
                        This is a historical estimate recorded before OpenAI was removed from rank
                        checks. New checks use measured providers only.
                      </p>
                    )}
                  </div>

                  <dl className="grid gap-3 text-sm sm:grid-cols-2 lg:grid-cols-4">
                    <div>
                      <dt className="text-xs text-muted">Market</dt>
                      <dd className="font-medium text-foreground">
                        {result.location.name}
                        <span className="ml-1 text-xs text-muted">({result.location.code})</span>
                      </dd>
                    </div>
                    <div>
                      <dt className="text-xs text-muted">Language</dt>
                      <dd className="font-medium text-foreground">
                        {result.language.name}
                        <span className="ml-1 text-xs text-muted">({result.language.code})</span>
                      </dd>
                    </div>
                    <div>
                      <dt className="text-xs text-muted">Device</dt>
                      <dd className="font-medium text-foreground">{result.device}</dd>
                    </div>
                    <div>
                      <dt className="text-xs text-muted">Depth checked</dt>
                      <dd className="font-medium tabular-nums text-foreground">
                        {formatNumber(result.depthChecked)} results
                      </dd>
                    </div>
                  </dl>
                </div>

                <div className="rounded-lg border border-border bg-surface p-4">
                  <p className="text-xs font-medium uppercase tracking-wide text-muted">SERP features</p>
                  <div className="mt-2">
                    <SerpFeatureBadges
                      features={result.serpFeatures}
                      emptyLabel="None observed on this check."
                    />
                  </div>
                  <dl className="mt-4 space-y-2 text-xs">
                    <div className="flex justify-between gap-3">
                      <dt className="text-muted">Provider</dt>
                      <dd className="text-right font-medium text-foreground">{result.provider}</dd>
                    </div>
                    <div className="flex justify-between gap-3">
                      <dt className="text-muted">Checked</dt>
                      <dd className="text-right text-foreground">{formatDateTime(result.checkedAt)}</dd>
                    </div>
                    <div className="flex justify-between gap-3">
                      <dt className="text-muted">Keyword key</dt>
                      <dd className="text-right font-mono text-[11px] text-foreground">{result.keywordKey}</dd>
                    </div>
                  </dl>
                </div>
              </div>

              {result.source === 'openai-estimate' && (
                <Alert variant="warning" title="Historical estimate">
                  This observation predates the removal of OpenAI from keyword-rank checks. It is
                  still shown for provenance and is never used as the baseline for a measured check.
                </Alert>
              )}

              {result.result ? (
                <div className="rounded-lg border border-border p-4">
                  <p className="text-xs font-medium uppercase tracking-wide text-muted">Matching result</p>
                  <a
                    href={result.result.url}
                    target="_blank"
                    rel="noreferrer noopener"
                    className="mt-2 inline-flex items-start gap-1.5 break-all text-sm font-medium text-primary hover:underline"
                  >
                    <ExternalLink aria-hidden="true" className="mt-0.5 h-3.5 w-3.5 shrink-0" />
                    {result.result.url}
                  </a>
                  {result.result.title && (
                    <p className="mt-1 text-sm font-medium text-foreground">{result.result.title}</p>
                  )}
                  {result.result.snippet && (
                    <p className="mt-1 text-sm text-muted">{result.result.snippet}</p>
                  )}
                </div>
              ) : (
                <div className="rounded-lg border border-border p-4">
                  <p className="text-sm font-medium text-foreground">No matching organic result</p>
                  <p className="mt-1 text-sm text-muted">
                    {result.positionLabel} Try a broader keyword, a different market, or a deeper
                    provider depth if the domain ranks further down.
                  </p>
                </div>
              )}

              <div className="flex flex-wrap gap-2 border-t border-border pt-4">
                <Button variant="secondary" size="sm" onClick={() => setResult(null)}>
                  Check another keyword
                </Button>
                <Link
                  to="/backlinks"
                  className={buttonVariants({ variant: 'secondary', size: 'sm' })}
                >
                  Check domain authority
                </Link>
              </div>
            </CardContent>
          </Card>

          <RankHistorySection keywordKey={result.keywordKey} checkedAt={result.checkedAt} />
        </>
      )}
    </div>
  );
}
