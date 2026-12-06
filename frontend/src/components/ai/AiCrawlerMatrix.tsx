import { CheckCircle2, HelpCircle, XCircle } from 'lucide-react';
import type { AiCrawlerAccess } from '../../types/api';
import { Badge, type BadgeVariant } from '../ui/badge';
import { cn } from '../../utils/utils';

export function crawlerBadgeVariant(status: AiCrawlerAccess['status']): BadgeVariant {
  if (status === 'allowed') return 'success';
  if (status === 'blocked') return 'danger';
  return 'warning';
}

export function CrawlerStatusBadge({ status }: { status: AiCrawlerAccess['status'] }): JSX.Element {
  const Icon = status === 'allowed' ? CheckCircle2 : status === 'blocked' ? XCircle : HelpCircle;
  const label = status === 'allowed' ? 'Allowed' : status === 'blocked' ? 'Blocked' : 'Unknown';
  return (
    <Badge variant={crawlerBadgeVariant(status)}>
      <Icon className="h-3 w-3" aria-hidden="true" />
      {label}
    </Badge>
  );
}

export interface AiCrawlerMatrixProps {
  crawlers: AiCrawlerAccess[];
  className?: string;
}

/**
 * robots.txt permission matrix for the AI crawlers SiteLens can verify. The note column
 * deliberately separates crawl permission from citation or ranking claims.
 */
export function AiCrawlerMatrix({ crawlers, className }: AiCrawlerMatrixProps): JSX.Element {
  if (crawlers.length === 0) {
    return (
      <p className={cn('text-sm text-muted', className)}>
        No AI crawler matrix is stored for this audit. Run a new audit to capture it.
      </p>
    );
  }

  return (
    <div className={cn('overflow-x-auto', className)}>
      <table className="w-full min-w-[640px] border-collapse text-sm">
        <thead>
          <tr className="border-b border-border text-left text-xs uppercase tracking-wide text-muted">
            <th className="px-3 py-2 font-semibold">Crawler</th>
            <th className="px-3 py-2 font-semibold">Surface</th>
            <th className="px-3 py-2 font-semibold">Status</th>
            <th className="px-3 py-2 font-semibold">Evidence</th>
          </tr>
        </thead>
        <tbody>
          {crawlers.map((crawler) => (
            <tr key={crawler.key} className="border-b border-border/70 last:border-0">
              <td className="px-3 py-3 align-top">
                <div className="font-mono text-xs font-semibold text-foreground">{crawler.bot}</div>
                <div className="mt-0.5 text-xs text-muted">{crawler.engine}</div>
              </td>
              <td className="max-w-[15rem] px-3 py-3 align-top text-xs leading-relaxed text-muted">
                {crawler.surface}
              </td>
              <td className="px-3 py-3 align-top">
                <CrawlerStatusBadge status={crawler.status} />
                <div className="mt-1 text-[0.65rem] text-muted">
                  {crawler.explicit ? 'Explicit group' : 'Wildcard / default'}
                </div>
              </td>
              <td className="max-w-[20rem] px-3 py-3 align-top text-xs leading-relaxed text-muted">
                {crawler.rule ? (
                  <code className="mb-1 block rounded bg-surface px-1.5 py-0.5 font-mono text-[0.65rem] text-foreground">
                    {crawler.rule}
                  </code>
                ) : null}
                {crawler.note}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
