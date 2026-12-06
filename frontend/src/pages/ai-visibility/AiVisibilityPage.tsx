import { useState, type FormEvent } from 'react';
import {
  Bot,
  CheckCircle2,
  CircleSlash2,
  Globe2,
  Info,
  Search,
  Sparkles,
} from 'lucide-react';
import { api } from '../../services/api/endpoints';
import { ApiError, toApiError } from '../../services/api/errors';
import { AuthGatekeeperMeter, useAuthGatekeeper } from '../../components/gate/AuthGatekeeper';
import { validateAuditUrl } from '../../utils/validation';
import { PageHeader } from '../../components/layout/PageHeader';
import { AiCrawlerMatrix } from '../../components/ai/AiCrawlerMatrix';
import { MetricTile } from '../../components/common/MetricTile';
import { ScoreRing } from '../../components/common/ScoreRing';
import { Badge } from '../../components/ui/badge';
import { Button } from '../../components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '../../components/ui/card';
import { ErrorState } from '../../components/ui/error-state';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { Skeleton } from '../../components/ui/skeleton';
import { formatDateTime, formatNumber } from '../../utils/format';
import type { AiVisibilityResponse } from '../../types/api';
import { cn } from '../../utils/utils';

type ResultState =
  | { status: 'idle' }
  | { status: 'loading' }
  | { status: 'success'; data: AiVisibilityResponse }
  | { status: 'error'; error: ApiError };

const ENGINE_TONE: Record<string, 'success' | 'warning' | 'neutral'> = {
  measured: 'success',
  'not-configured': 'warning',
};

export function AiVisibilityPage(): JSX.Element {
  const { gate } = useAuthGatekeeper();
  const [url, setUrl] = useState('');
  const [fieldError, setFieldError] = useState<string | null>(null);
  const [result, setResult] = useState<ResultState>({ status: 'idle' });

  const onSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const validationMessage = validateAuditUrl(url);
    setFieldError(validationMessage);
    if (validationMessage) return;
    await runCheck(url.trim());
  };

  const runCheck = async (target: string) => {
    const allowed = await gate(async () => {
      setResult({ status: 'loading' });
      try {
        const data = await api.aiVisibility({ url: target });
        setResult({ status: 'success', data });
      } catch (error) {
        setResult({ status: 'error', error: toApiError(error) });
      }
    });
    if (!allowed) setResult({ status: 'idle' });
  };

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="AI Visibility"
        title="Prompt, brand and AI crawler evidence"
        description="See which AI crawlers may access the page, how the brand appears in the page's own content, and the prompts worth tracking. Live answer citations stay explicitly unmeasured until a generative-search provider is configured."
        actions={
          <Badge variant="outline" className="h-8 px-3">
            <Bot className="h-3.5 w-3.5" aria-hidden="true" />
            Evidence, not estimates
          </Badge>
        }
      />

      <Card>
        <CardHeader>
          <CardTitle>Check a page for AI-search readiness</CardTitle>
          <p className="text-sm text-muted">
            The page is fetched once. robots.txt, on-page brand signals and crawler permissions are
            measured; citations are never invented.
          </p>
        </CardHeader>
        <CardContent>
          <form onSubmit={onSubmit} noValidate className="space-y-4">
            <div>
              <Label htmlFor="ai-visibility-url">Page URL</Label>
              <div className="flex flex-col gap-2 sm:flex-row">
                <div className="relative flex-1">
                  <Search
                    aria-hidden="true"
                    className="pointer-events-none absolute left-2.5 top-1/2 h-4 w-4 -translate-y-1/2 text-muted"
                  />
                  <Input
                    id="ai-visibility-url"
                    name="url"
                    placeholder="https://example.com/page"
                    className="pl-8"
                    value={url}
                    invalid={fieldError !== null}
                    aria-describedby={fieldError ? 'ai-visibility-url-error' : undefined}
                    onChange={(event) => {
                      setUrl(event.target.value);
                      if (fieldError) setFieldError(null);
                    }}
                  />
                </div>
                <Button type="submit" variant="brand" loading={result.status === 'loading'} className="h-10">
                  {result.status === 'loading' ? 'Checking evidence…' : 'Check AI visibility'}
                </Button>
              </div>
              {fieldError && (
                <p id="ai-visibility-url-error" role="alert" className="mt-1.5 text-sm text-danger">
                  {fieldError}
                </p>
              )}
            </div>
            <AuthGatekeeperMeter />
          </form>
        </CardContent>
      </Card>

      {result.status === 'idle' && (
        <Card className="border-dashed bg-card/70">
          <CardContent className="flex gap-4">
            <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-primary-bg text-primary">
              <Sparkles className="h-5 w-5" aria-hidden="true" />
            </span>
            <div className="space-y-1">
              <p className="font-semibold text-foreground">What this board measures</p>
              <p className="text-sm text-muted">
                Crawler access from robots.txt, brand presence in the title, description, headings and
                body, structured brand data, and four neutral prompt templates. Answer-engine citations
                require a configured provider and are marked unavailable otherwise.
              </p>
            </div>
          </CardContent>
        </Card>
      )}

      {result.status === 'loading' && (
        <div className="space-y-6">
          <Skeleton className="h-64 w-full rounded-2xl" />
          <Skeleton className="h-72 w-full rounded-2xl" />
        </div>
      )}

      {result.status === 'error' && <ErrorState error={result.error} onRetry={() => void runCheck(url.trim())} />}

      {result.status === 'success' && <VisibilityResult data={result.data} />}
    </div>
  );
}

function VisibilityResult({ data }: { data: AiVisibilityResponse }): JSX.Element {
  const allowed = data.crawlers.filter((crawler) => crawler.status === 'allowed').length;
  const blocked = data.crawlers.filter((crawler) => crawler.status === 'blocked').length;

  return (
    <div className="space-y-6">
      <Card className="overflow-hidden">
        <CardHeader className="flex-row items-start justify-between gap-4 space-y-0">
          <div className="min-w-0 space-y-1">
            <div className="flex flex-wrap items-center gap-2">
              <CardTitle>{data.brand.name}</CardTitle>
              <Badge variant="primary">{data.brand.source ?? 'brand evidence'}</Badge>
              <Badge variant={data.measurement.status === 'unavailable' ? 'warning' : 'success'}>
                {data.measurement.status === 'unavailable' ? 'Citations not measured' : 'Citations measured'}
              </Badge>
            </div>
            <p className="break-words text-sm text-muted">{data.finalUrl}</p>
            <p className="text-xs text-muted">Checked {formatDateTime(data.checkedAt)}</p>
          </div>
        </CardHeader>
        <CardContent>
          <div className="grid gap-6 lg:grid-cols-[14rem_minmax(0,1fr)]">
            <div className="flex flex-col items-center justify-center gap-2 rounded-2xl border border-border bg-surface p-6">
              <ScoreRing score={data.readinessScore} size={150} label="AI readiness score" />
              <p className="text-center text-sm font-medium text-foreground">AI readiness</p>
              <p className="text-center text-xs text-muted">
                Local evidence only — not a visibility rank
              </p>
            </div>

            <div className="space-y-4">
              <div className="grid gap-3 sm:grid-cols-3">
                <MetricTile label="Crawlers allowed" value={formatNumber(allowed)} tone="success" />
                <MetricTile label="Crawlers blocked" value={formatNumber(blocked)} tone={blocked > 0 ? 'danger' : 'default'} />
                <MetricTile
                  label="Brand in body"
                  value={formatNumber(data.brand.mentions.body)}
                  hint="case-insensitive mentions"
                />
              </div>
              <div className="grid gap-2 sm:grid-cols-2">
                {data.readinessSignals.map((signal) => (
                  <div
                    key={signal.label}
                    className="flex items-start gap-2 rounded-xl border border-border bg-surface/60 p-3"
                  >
                    {signal.present ? (
                      <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-success" aria-hidden="true" />
                    ) : (
                      <CircleSlash2 className="mt-0.5 h-4 w-4 shrink-0 text-muted" aria-hidden="true" />
                    )}
                    <div>
                      <p className="text-sm font-medium text-foreground">{signal.label}</p>
                      <p className="text-xs leading-relaxed text-muted">{signal.detail}</p>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          </div>
        </CardContent>
      </Card>

      <div className="grid gap-6 xl:grid-cols-[minmax(0,1.55fr)_minmax(18rem,0.9fr)]">
        <Card>
          <CardHeader>
            <CardTitle>AI crawler accessibility</CardTitle>
            <p className="text-sm text-muted">
              Parsed from the site&apos;s robots.txt for the checked URL path. Allowed means crawl
              permission, not a citation.
            </p>
          </CardHeader>
          <CardContent className="pt-0">
            <AiCrawlerMatrix crawlers={data.crawlers} />
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Answer-engine coverage</CardTitle>
            <p className="text-sm text-muted">{data.measurement.summary}</p>
          </CardHeader>
          <CardContent className="space-y-3">
            {data.measurement.engines.map((engine) => (
              <div key={engine.key} className="rounded-xl border border-border bg-surface/60 p-3">
                <div className="flex items-center justify-between gap-2">
                  <span className="text-sm font-semibold text-foreground">{engine.label}</span>
                  <Badge variant={ENGINE_TONE[engine.status] ?? 'warning'}>
                    {engine.status === 'not-configured' ? 'Not configured' : engine.status}
                  </Badge>
                </div>
                <p className="mt-1 text-xs leading-relaxed text-muted">{engine.reason}</p>
              </div>
            ))}
          </CardContent>
        </Card>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>Prompt and brand citation board</CardTitle>
          <p className="text-sm text-muted">
            Neutral prompts derived from the brand name. Each prompt shows the on-page evidence that
            already exists; measured engine citations would appear here when a provider is connected.
          </p>
        </CardHeader>
        <CardContent className="grid gap-4 md:grid-cols-2">
          {data.prompts.map((prompt) => (
            <div key={prompt.id} className="flex flex-col gap-3 rounded-2xl border border-border bg-surface/60 p-4">
              <div className="flex items-start justify-between gap-3">
                <p className="text-sm font-semibold leading-snug text-foreground">{prompt.prompt}</p>
                <Badge variant="outline">{prompt.intent}</Badge>
              </div>
              <ul className="space-y-1.5">
                {prompt.sourceSignals.map((signal) => (
                  <li key={signal} className="flex items-start gap-2 text-xs leading-relaxed text-muted">
                    <CheckCircle2 className="mt-0.5 h-3.5 w-3.5 shrink-0 text-success" aria-hidden="true" />
                    {signal}
                  </li>
                ))}
              </ul>
              <div
                className={cn(
                  'mt-auto flex items-center gap-2 rounded-xl border border-dashed border-border px-3 py-2 text-xs text-muted',
                )}
              >
                <Info className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
                No measured answer citation for ChatGPT, Claude, Perplexity or Google AI Overviews.
              </div>
            </div>
          ))}
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle className="flex items-center gap-2">
            <Globe2 className="h-4 w-4 text-muted" aria-hidden="true" />
            Scope and limitations
          </CardTitle>
        </CardHeader>
        <CardContent>
          <ul className="space-y-2 text-sm text-muted">
            {data.limitations.map((limitation) => (
              <li key={limitation} className="flex gap-2">
                <span aria-hidden="true" className="mt-2 h-1.5 w-1.5 shrink-0 rounded-full bg-warning" />
                {limitation}
              </li>
            ))}
          </ul>
        </CardContent>
      </Card>
    </div>
  );
}
