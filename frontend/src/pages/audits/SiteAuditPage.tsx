import { useState } from 'react';
import { Link } from 'react-router-dom';
import { Plus } from 'lucide-react';
import { api } from '../../services/api/endpoints';
import { useAsync } from '../../state/useAsync';
import { usePageRefresh, useShell } from '../../components/layout/AppShell';
import { PageHeader } from '../../components/layout/PageHeader';
import { buttonVariants } from '../../components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '../../components/ui/card';
import { EmptyState } from '../../components/ui/empty-state';
import { ErrorState } from '../../components/ui/error-state';
import { Pagination } from '../../components/common/Pagination';
import { Badge } from '../../components/ui/badge';
import { Skeleton } from '../../components/ui/skeleton';
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from '../../components/ui/table';
import { toneForScore } from '../../components/ui/progress';
import { displayUrl, formatNumber, formatRelativeTime } from '../../utils/format';
import { cn } from '../../utils/utils';

const PAGE_SIZE = 20;

const SCORE_TONE = {
  success: 'text-success',
  primary: 'text-primary',
  warning: 'text-warning',
  danger: 'text-danger',
} as const;

export function SiteAuditPage(): JSX.Element {
  const [page, setPage] = useState(0);
  const { auditQuery } = useShell();
  const { status, data, error, refresh } = useAsync((signal) => api.listAudits(page, PAGE_SIZE, signal), [page]);
  usePageRefresh(refresh);

  const isLoading = status === 'loading' && data === null;
  const query = auditQuery.trim().toLowerCase();
  const items = data?.items ?? [];
  const filtered = query.length > 0 ? items.filter((item) => item.url.toLowerCase().includes(query)) : items;

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Site Audit"
        title="Audit history"
        description="Every audit in one place. Open a report to inspect severity, category scores and plain-English fixes."
        actions={
          <Link to="/audits/new" className={buttonVariants({ variant: 'brand' })}>
            <Plus aria-hidden="true" className="h-4 w-4" />
            New audit
          </Link>
        }
      />

      {error && data === null ? (
        <ErrorState error={error} onRetry={refresh} />
      ) : (
        <Card>
          <CardHeader className="flex-row items-center justify-between gap-3">
            <div>
              <CardTitle>Recent audits</CardTitle>
              <p className="mt-0.5 text-xs text-muted">
                Static-HTML analysis with per-category scores and actionable findings.
              </p>
            </div>
            {data && <Badge variant="neutral">{formatNumber(data.total)} total</Badge>}
          </CardHeader>
          <CardContent>
            {isLoading ? (
              <div className="space-y-2">
                {Array.from({ length: 6 }, (_, index) => (
                  <Skeleton key={index} className="h-11 w-full" />
                ))}
              </div>
            ) : items.length === 0 ? (
              <EmptyState
                title="No audits yet"
                description="Run your first on-page audit to see scores, categories and findings here."
                action={
                  <Link to="/audits/new" className={buttonVariants({ size: 'sm' })}>
                    Run your first audit
                  </Link>
                }
              />
            ) : query.length > 0 && filtered.length === 0 ? (
              <EmptyState
                title="No audits match your filter"
                description={`Nothing in the loaded audits matches “${auditQuery}”. This filter only covers the audits loaded on this page.`}
              />
            ) : (
              <>
                {query.length > 0 && (
                  <p className="mb-3 text-xs text-muted">
                    Filtering the {items.length} loaded audit{items.length === 1 ? '' : 's'} by URL.
                  </p>
                )}
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>URL</TableHead>
                      <TableHead className="text-right">Score</TableHead>
                      <TableHead className="text-right">Errors</TableHead>
                      <TableHead className="text-right">Warnings</TableHead>
                      <TableHead className="text-right">Checked</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {filtered.map((audit) => (
                      <TableRow key={audit.id} className="hover:bg-surface">
                        <TableCell className="max-w-[26rem]">
                          <Link
                            to={`/audits/${audit.id}`}
                            title={audit.url}
                            className="block truncate font-medium text-foreground hover:text-primary hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ring)]"
                          >
                            {displayUrl(audit.url)}
                          </Link>
                        </TableCell>
                        <TableCell className="text-right">
                          <span className={cn('font-semibold tabular-nums', SCORE_TONE[toneForScore(audit.seoScore)])}>
                            {audit.seoScore}
                          </span>
                        </TableCell>
                        <TableCell className="text-right">
                          {audit.criticalCount > 0 ? (
                            <Badge variant="danger">{formatNumber(audit.criticalCount)}</Badge>
                          ) : (
                            <span className="text-muted">0</span>
                          )}
                        </TableCell>
                        <TableCell className="text-right">
                          {audit.warningCount > 0 ? (
                            <Badge variant="warning">{formatNumber(audit.warningCount)}</Badge>
                          ) : (
                            <span className="text-muted">0</span>
                          )}
                        </TableCell>
                        <TableCell className="text-right text-muted" title={audit.checkedAt}>
                          {formatRelativeTime(audit.checkedAt)}
                        </TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
                <Pagination
                  className="mt-4"
                  page={data?.page ?? page}
                  size={data?.size ?? PAGE_SIZE}
                  total={data?.total ?? 0}
                  onPageChange={setPage}
                  disabled={status === 'loading'}
                />
              </>
            )}
          </CardContent>
        </Card>
      )}
    </div>
  );
}
