import { Link } from 'react-router-dom';
import type { OverviewRecentAudit } from '../../types/api';
import { buttonVariants } from '../../components/ui/button';
import { Badge } from '../../components/ui/badge';
import { EmptyState } from '../../components/ui/empty-state';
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

const SCORE_TONE: Record<ReturnType<typeof toneForScore>, string> = {
  success: 'text-success',
  primary: 'text-primary',
  warning: 'text-warning',
  danger: 'text-danger',
};

export interface RecentAuditsTableProps {
  audits: OverviewRecentAudit[];
  isLoading: boolean;
  /** Client-side URL filter from the Topbar (applied over loaded audits only). */
  query?: string;
}

export function RecentAuditsTable({ audits, isLoading, query = '' }: RecentAuditsTableProps): JSX.Element {
  const normalized = query.trim().toLowerCase();
  const filtered = normalized.length > 0 ? audits.filter((audit) => audit.url.toLowerCase().includes(normalized)) : audits;

  if (isLoading) {
    return (
      <div className="space-y-2">
        <Skeleton className="h-10 w-full" />
        <Skeleton className="h-10 w-full" />
        <Skeleton className="h-10 w-full" />
      </div>
    );
  }

  if (filtered.length === 0) {
    return normalized.length > 0 ? (
      <EmptyState title="No audits match your filter" description={`Nothing in the loaded audits matches “${query}”.`} />
    ) : (
      <EmptyState
        title="No audits yet"
        description="Run your first on-page audit to see its score and findings here."
        action={
          <Link to="/audits/new" className={buttonVariants({ size: 'sm' })}>
            New audit
          </Link>
        }
      />
    );
  }

  return (
    <Table>
      <TableHeader>
        <TableRow>
          <TableHead>URL</TableHead>
          <TableHead className="text-right">Score</TableHead>
          <TableHead className="text-right">Critical</TableHead>
          <TableHead className="text-right">Warnings</TableHead>
          <TableHead className="text-right">Checked</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {filtered.map((audit) => (
          <TableRow key={audit.id} className="hover:bg-surface">
            <TableCell className="max-w-[22rem]">
              <Link
                to={`/audits/${audit.id}`}
                className="block truncate font-medium text-foreground hover:text-primary hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ring)]"
                title={audit.url}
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
  );
}
