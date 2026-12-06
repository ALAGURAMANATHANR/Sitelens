import { useMemo, useState, type FormEvent } from 'react';
import { Download } from 'lucide-react';
import { api } from '../../services/api/endpoints';
import { toApiError, type ApiError } from '../../services/api/errors';
import { csvFilename, downloadCsv } from '../../utils/csv';
import { formatDate, formatDateTime, formatNumber } from '../../utils/format';
import { normalizeDomain, validateDomain } from '../../utils/validation';
import { activeDomainProvider, missingProviderProperties } from '../../utils/providers';
import { useAsync } from '../../state/useAsync';
import { usePageRefresh, useShell } from '../../components/layout/AppShell';
import { PageHeader } from '../../components/layout/PageHeader';
import { ChartCard } from '../../components/charts/ChartCard';
import { ScoreTrendChart } from '../../components/charts/ScoreTrendChart';
import { RankHistoryChart } from '../../components/charts/RankHistoryChart';
import { SeverityBreakdownChart } from '../../components/charts/SeverityBreakdownChart';
import { ProviderNotice, missingPropertiesFromError } from '../../components/common/ProviderNotice';
import { Badge } from '../../components/ui/badge';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { ErrorState } from '../../components/ui/error-state';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { Select } from '../../components/ui/select';
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from '../../components/ui/table';
import { DomainHistoryChart } from '../backlinks/components/DomainHistoryChart';
import type { AuditFinding, AuditReport, DomainRatingResponse, KeywordHistoryResponse } from '../../types/api';

/* ------------------------------------------------------------------ */
/* Helpers                                                             */
/* ------------------------------------------------------------------ */

function countSeverities(findings: AuditFinding[]): Record<string, number> {
  const counts: Record<string, number> = { critical: 0, warning: 0, passed: 0, info: 0, unavailable: 0 };
  for (const finding of findings) {
    counts[finding.severity] = (counts[finding.severity] ?? 0) + 1;
  }
  return counts;
}

const SEVERITY_KEYS = [
  { key: 'critical', label: 'Critical', colorIndex: 3 },
  { key: 'warning', label: 'Warning', colorIndex: 2 },
  { key: 'passed', label: 'Passed', colorIndex: 1 },
  { key: 'info', label: 'Info', colorIndex: 0 },
  { key: 'unavailable', label: 'Not performed', colorIndex: 4 },
];

const CHECK_KEYS = [
  { key: 'passed', label: 'Passed', colorIndex: 1 },
  { key: 'warning', label: 'Warning', colorIndex: 2 },
  { key: 'failed', label: 'Failed', colorIndex: 3 },
];

function categoryCheckRows(report: AuditReport): Array<{ label: string; passed: number; warning: number; failed: number }> {
  return report.categories.map((category) => {
    const findings = report.findings.filter((finding) => finding.category === category.key);
    return {
      label: category.label,
      passed: findings.filter((finding) => finding.severity === 'passed').length,
      warning: findings.filter((finding) => finding.severity === 'warning').length,
      failed: findings.filter((finding) => finding.severity === 'critical').length,
    };
  });
}

/* ------------------------------------------------------------------ */
/* Sections                                                            */
/* ------------------------------------------------------------------ */

function ScoreTrendSection({ version }: { version: number }): JSX.Element {
  const { status, data, error, refresh } = useAsync((signal) => api.listAudits(0, 100, signal), [version]);

  const audits = data?.items ?? [];
  const trend = useMemo(
    () =>
      [...audits]
        .sort((a, b) => (a.checkedAt < b.checkedAt ? -1 : a.checkedAt > b.checkedAt ? 1 : 0))
        .map((audit) => ({ checkedAt: audit.checkedAt, seoScore: audit.seoScore })),
    [audits],
  );

  const exportCsv = () => {
    downloadCsv(
      csvFilename('seo-audits'),
      ['checkedAt', 'url', 'seoScore', 'criticalCount', 'warningCount'],
      trend.map((point, index) => {
        const audit = [...audits].sort((a, b) => (a.checkedAt < b.checkedAt ? -1 : a.checkedAt > b.checkedAt ? 1 : 0))[index];
        return [point.checkedAt, audit?.url ?? '', point.seoScore, audit?.criticalCount ?? '', audit?.warningCount ?? ''];
      }),
    );
  };

  return (
    <ChartCard
      title="SEO score trend"
      description="Every audit, oldest to newest."
      isLoading={status === 'loading' && data === null}
      error={data === null ? error : null}
      onRetry={refresh}
      isEmpty={trend.length === 0}
      emptyTitle="No audits to chart"
      emptyDescription="Run an on-page audit to build the score trend."
      actions={
        <Button variant="secondary" size="sm" onClick={exportCsv} disabled={trend.length === 0}>
          <Download aria-hidden="true" className="h-3.5 w-3.5" />
          CSV
        </Button>
      }
    >
      <div className="flex h-full flex-col gap-4">
        <div className="min-h-0 flex-1">
          <ScoreTrendChart data={trend} />
        </div>
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Checked</TableHead>
              <TableHead className="text-right">Score</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {[...trend].reverse().slice(0, 8).map((point) => (
              <TableRow key={point.checkedAt}>
                <TableCell className="text-muted">{formatDateTime(point.checkedAt)}</TableCell>
                <TableCell className="text-right tabular-nums">{point.seoScore}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </div>
    </ChartCard>
  );
}

function KeywordHistorySection({ version }: { version: number }): JSX.Element {
  const keywordsState = useAsync((signal) => api.listKeywords(signal), [version]);
  const keywords = keywordsState.data?.items ?? [];
  const [keywordKey, setKeywordKey] = useState('');

  const selectedKey = keywordKey || (keywords[0]?.keywordKey ?? '');
  const historyState = useAsync<KeywordHistoryResponse | null>(
    async (signal) => (selectedKey ? await api.keywordHistory(selectedKey, signal) : null),
    [selectedKey, version],
  );
  const history = historyState.data;

  const points = (history?.entries ?? []).map((entry) => ({
    checkedAt: entry.checkedAt,
    seriesKey: history?.keyword ?? 'Position',
    position: entry.position,
  }));

  const exportCsv = () => {
    if (!history) return;
    downloadCsv(
      csvFilename('seo-keyword-history'),
      ['checkedAt', 'position', 'found', 'depthChecked'],
      history.entries.map((entry) => [entry.checkedAt, entry.position ?? '', entry.found, entry.depthChecked]),
    );
  };

  const actions = (
    <>
      {keywords.length > 0 && (
        <Select
          aria-label="Keyword"
          value={selectedKey}
          onChange={(event) => setKeywordKey(event.target.value)}
          className="w-56"
        >
          {keywords.map((item) => (
            <option key={item.keywordKey} value={item.keywordKey}>
              {item.keyword} ({item.targetDomain})
            </option>
          ))}
        </Select>
      )}
      <Button variant="secondary" size="sm" onClick={exportCsv} disabled={!history}>
        <Download aria-hidden="true" className="h-3.5 w-3.5" />
        CSV
      </Button>
    </>
  );

  return (
    <ChartCard
      title="Keyword ranking history"
      description="Position over time for a checked keyword. Gaps mean the domain was not found."
      isLoading={keywordsState.status === 'loading' || historyState.status === 'loading'}
      error={keywordsState.data === null ? keywordsState.error : null}
      onRetry={() => {
        void keywordsState.refresh();
        void historyState.refresh();
      }}
      isEmpty={points.length === 0}
      emptyTitle="No keyword history"
      emptyDescription={
        keywords.length === 0
          ? 'Run a keyword rank check first, then its ranking history will appear here.'
          : 'The selected keyword has no recorded checks yet.'
      }
      actions={actions}
    >
      <div className="flex h-full flex-col gap-4">
        <div className="min-h-0 flex-1">
          <RankHistoryChart points={points} />
        </div>
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Checked</TableHead>
              <TableHead className="text-right">Position</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {[...(history?.entries ?? [])].reverse().slice(0, 8).map((entry) => (
              <TableRow key={entry.checkedAt}>
                <TableCell className="text-muted">{formatDateTime(entry.checkedAt)}</TableCell>
                <TableCell className="text-right tabular-nums">
                  {entry.position === null || !entry.found ? 'Not found' : `#${entry.position}`}
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </div>
    </ChartCard>
  );
}

function DomainMetricsSection(): JSX.Element {
  const { providers } = useShell();
  const [domain, setDomain] = useState('');
  const [fieldError, setFieldError] = useState<string | null>(null);
  const [result, setResult] = useState<DomainRatingResponse | null>(null);
  const [error, setError] = useState<ApiError | null>(null);
  const [loading, setLoading] = useState(false);

  const provider = activeDomainProvider(providers.data);

  const run = async (value: string) => {
    setLoading(true);
    setError(null);
    try {
      setResult(await api.domainRating({ domain: value }));
    } catch (err) {
      setError(toApiError(err));
      setResult(null);
    } finally {
      setLoading(false);
    }
  };

  const onSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const message = validateDomain(domain);
    setFieldError(message);
    if (message) return;
    await run(normalizeDomain(domain));
  };

  const exportCsv = () => {
    if (!result) return;
    downloadCsv(
      csvFilename('seo-domain-metrics'),
      ['recordedAt', 'source', 'domainRank', 'referringDomains', 'backlinks'],
      result.history.map((point) => [
        point.recordedAt,
        point.source,
        point.domainRank ?? '',
        point.referringDomains ?? '',
        point.backlinks ?? '',
      ]),
    );
  };

  return (
    <div className="space-y-4">
      {provider !== null && !provider.configured && (
        <ProviderNotice
          providerName={provider.status.displayName}
          reason={provider.status.reason}
          missingProperties={missingProviderProperties(provider)}
        />
      )}
      {error && error.code === 'PROVIDER_NOT_CONFIGURED' && (
        <ProviderNotice missingProperties={missingPropertiesFromError(error)} />
      )}

      <Card>
        <form onSubmit={onSubmit} noValidate className="flex flex-col gap-3 p-5 sm:flex-row sm:items-end">
          <div className="flex-1">
            <Label htmlFor="report-domain">Domain metric history</Label>
            <Input
              id="report-domain"
              placeholder="example.com"
              value={domain}
              invalid={fieldError !== null}
              aria-describedby={fieldError ? 'report-domain-error' : undefined}
              onChange={(event) => {
                setDomain(event.target.value);
                if (fieldError) setFieldError(null);
              }}
            />
            {fieldError && (
              <p id="report-domain-error" role="alert" className="mt-1.5 text-sm text-danger">
                {fieldError}
              </p>
            )}
          </div>
          <Button type="submit" loading={loading}>
            {loading ? 'Fetching…' : 'Fetch history'}
          </Button>
          <Button variant="secondary" type="button" onClick={exportCsv} disabled={!result}>
            <Download aria-hidden="true" className="h-3.5 w-3.5" />
            CSV
          </Button>
        </form>
      </Card>

      {error && error.code !== 'PROVIDER_NOT_CONFIGURED' && <ErrorState error={error} compact onRetry={() => void run(normalizeDomain(domain))} />}

      {result && (
        <>
          <DomainHistoryChart history={result.history} metricName={result.metricName} isLoading={loading} />
          <Card>
            <div className="p-1">
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Recorded</TableHead>
                    <TableHead>Source</TableHead>
                    <TableHead className="text-right">{result.metricName}</TableHead>
                    <TableHead className="text-right">Referring domains</TableHead>
                    <TableHead className="text-right">Backlinks</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {[...result.history].reverse().map((point) => (
                    <TableRow key={point.recordedAt}>
                      <TableCell className="text-muted">{formatDateTime(point.recordedAt)}</TableCell>
                      <TableCell>
                        <Badge variant={point.source === 'openai-estimate' ? 'neutral' : 'outline'}>
                          {point.source === 'openai-estimate' ? 'Estimated' : 'Measured'}
                        </Badge>
                      </TableCell>
                      <TableCell className="text-right tabular-nums">{formatNumber(point.domainRank)}</TableCell>
                      <TableCell className="text-right tabular-nums">{formatNumber(point.referringDomains)}</TableCell>
                      <TableCell className="text-right tabular-nums">{formatNumber(point.backlinks)}</TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </div>
          </Card>
        </>
      )}
    </div>
  );
}

function AuditBreakdownSection({ version }: { version: number }): JSX.Element {
  const auditsState = useAsync((signal) => api.listAudits(0, 100, signal), [version]);
  const audits = auditsState.data?.items ?? [];
  const [auditId, setAuditId] = useState('');
  const selectedId = auditId || (audits[0]?.id ?? '');

  const reportState = useAsync<AuditReport | null>(
    async (signal) => (selectedId ? await api.getAudit(selectedId, signal) : null),
    [selectedId, version],
  );
  const report = reportState.data;

  const severityRows = report
    ? [
        {
          label: 'All findings',
          ...countSeverities(report.findings),
        },
      ]
    : [];
  const checkRows = report ? categoryCheckRows(report) : [];
  const hasFindings = (report?.findings.length ?? 0) > 0;

  const exportSeverity = () => {
    if (!report) return;
    const counts = countSeverities(report.findings);
    downloadCsv(
      csvFilename('seo-audit-severity'),
      ['severity', 'count'],
      SEVERITY_KEYS.map((key) => [key.label, counts[key.key] ?? 0]),
    );
  };

  const exportChecks = () => {
    if (!report) return;
    downloadCsv(
      csvFilename('seo-category-checks'),
      ['category', 'passed', 'warning', 'failed'],
      checkRows.map((row) => [row.label, row.passed, row.warning, row.failed]),
    );
  };

  const selector = (
    <Select
      aria-label="Audit"
      value={selectedId}
      onChange={(event) => setAuditId(event.target.value)}
      className="w-64"
      disabled={audits.length === 0}
    >
      {audits.length === 0 ? (
        <option value="">No audits yet</option>
      ) : (
        audits.map((audit) => (
          <option key={audit.id} value={audit.id}>
            {audit.url} · {formatDate(audit.checkedAt)}
          </option>
        ))
      )}
    </Select>
  );

  return (
    <div className="space-y-6">
      <Card>
        <div className="flex flex-col gap-3 p-5 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <p className="text-sm font-semibold text-foreground">Audit issue analysis</p>
            <p className="text-sm text-muted">Severity mix and per-category check outcomes for a chosen audit.</p>
          </div>
          {selector}
        </div>
      </Card>

      <div className="grid gap-6 lg:grid-cols-2">
        <ChartCard
          title="Audit issue severity"
          description="Findings grouped by severity for the selected audit."
          isLoading={auditsState.status === 'loading' || reportState.status === 'loading'}
          error={reportState.data === null ? reportState.error : null}
          onRetry={reportState.refresh}
          isEmpty={!hasFindings}
          emptyTitle="No findings to break down"
          emptyDescription="Select an audit that produced findings."
          actions={
            <Button variant="secondary" size="sm" onClick={exportSeverity} disabled={!report}>
              <Download aria-hidden="true" className="h-3.5 w-3.5" />
              CSV
            </Button>
          }
        >
          <div className="flex h-full flex-col gap-4">
            <div className="min-h-0 flex-1">
              <SeverityBreakdownChart rows={severityRows} keys={SEVERITY_KEYS} stacked />
            </div>
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Severity</TableHead>
                  <TableHead className="text-right">Findings</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {report &&
                  SEVERITY_KEYS.map((key) => (
                    <TableRow key={key.key}>
                      <TableCell>{key.label}</TableCell>
                      <TableCell className="text-right tabular-nums">
                        {countSeverities(report.findings)[key.key] ?? 0}
                      </TableCell>
                    </TableRow>
                  ))}
              </TableBody>
            </Table>
          </div>
        </ChartCard>

        <ChartCard
          title="Passed / warning / failed checks"
          description="Check outcomes per category for the selected audit."
          isLoading={reportState.status === 'loading'}
          error={reportState.data === null ? reportState.error : null}
          onRetry={reportState.refresh}
          isEmpty={checkRows.length === 0}
          emptyTitle="No category breakdown"
          emptyDescription="This audit did not return category information."
          actions={
            <Button variant="secondary" size="sm" onClick={exportChecks} disabled={!report}>
              <Download aria-hidden="true" className="h-3.5 w-3.5" />
              CSV
            </Button>
          }
        >
          <div className="flex h-full flex-col gap-4">
            <div className="min-h-0 flex-1">
              <SeverityBreakdownChart rows={checkRows} keys={CHECK_KEYS} />
            </div>
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Category</TableHead>
                  <TableHead className="text-right">Passed</TableHead>
                  <TableHead className="text-right">Warning</TableHead>
                  <TableHead className="text-right">Failed</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {checkRows.map((row) => (
                  <TableRow key={row.label}>
                    <TableCell>{row.label}</TableCell>
                    <TableCell className="text-right tabular-nums">{row.passed}</TableCell>
                    <TableCell className="text-right tabular-nums">{row.warning}</TableCell>
                    <TableCell className="text-right tabular-nums">{row.failed}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
        </ChartCard>
      </div>
    </div>
  );
}

/* ------------------------------------------------------------------ */
/* Page                                                                */
/* ------------------------------------------------------------------ */

export function ReportsPage(): JSX.Element {
  const [version, setVersion] = useState(0);
  usePageRefresh(() => setVersion((value) => value + 1));

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Reports"
        title="Performance reports"
        description="Reusable charts and tables over real audit, keyword and provider data — each with a CSV export."
      />
      <ScoreTrendSection version={version} />
      <KeywordHistorySection version={version} />
      <AuditBreakdownSection version={version} />
      <DomainMetricsSection />
    </div>
  );
}
