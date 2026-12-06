import type { KeywordHistoryEntry } from '../../../types/api';
import { Badge } from '../../../components/ui/badge';
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from '../../../components/ui/table';
import { formatDateTime, formatNumber } from '../../../utils/format';
import { SerpFeatureBadges } from './SerpFeatureBadges';

export interface PositionHistoryTableProps {
  entries: KeywordHistoryEntry[];
}

/** Ranking history, newest first. Not-found entries show an explicit label. */
export function PositionHistoryTable({ entries }: PositionHistoryTableProps): JSX.Element {
  if (entries.length === 0) {
    return <p className="text-sm text-muted">No ranking history recorded yet.</p>;
  }

  const newestFirst = [...entries].sort((a, b) => (a.checkedAt < b.checkedAt ? 1 : a.checkedAt > b.checkedAt ? -1 : 0));

  return (
    <Table>
      <TableHeader>
        <TableRow>
          <TableHead>Checked</TableHead>
          <TableHead>Position</TableHead>
          <TableHead>Source</TableHead>
          <TableHead>SERP features</TableHead>
          <TableHead className="text-right">Depth checked</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {newestFirst.map((entry) => (
          <TableRow key={entry.checkedAt}>
            <TableCell className="text-muted">{formatDateTime(entry.checkedAt)}</TableCell>
            <TableCell>
              {entry.position === null || !entry.found ? (
                <Badge variant="neutral">
                  Not found in the first {formatNumber(entry.depthChecked)} results checked.
                </Badge>
              ) : (
                <Badge variant="outline" className="font-semibold">
                  #{entry.position}
                </Badge>
              )}
            </TableCell>
            <TableCell>
              <Badge variant={entry.source === 'openai-estimate' ? 'neutral' : 'outline'}>
                {entry.source === 'openai-estimate' ? 'Estimated' : 'Measured'}
              </Badge>
            </TableCell>
            <TableCell className="max-w-[20rem]">
              <SerpFeatureBadges features={entry.serpFeatures} limit={3} />
            </TableCell>
            <TableCell className="text-right tabular-nums text-muted">
              {formatNumber(entry.depthChecked)}
            </TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}
