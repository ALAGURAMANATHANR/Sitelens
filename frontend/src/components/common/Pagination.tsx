import { ChevronLeft, ChevronRight } from 'lucide-react';
import { Button } from '../ui/button';
import { cn } from '../../utils/utils';

export interface PaginationProps {
  page: number;
  size: number;
  total: number;
  onPageChange: (page: number) => void;
  disabled?: boolean;
  className?: string;
}

/** Offset pagination matching `GET /api/audits?page=&size=` (zero-based page). */
export function Pagination({
  page,
  size,
  total,
  onPageChange,
  disabled = false,
  className,
}: PaginationProps): JSX.Element {
  const pageCount = Math.max(1, Math.ceil(total / Math.max(size, 1)));
  const first = total === 0 ? 0 : page * size + 1;
  const last = Math.min((page + 1) * size, total);
  const canPrev = page > 0 && !disabled;
  const canNext = page + 1 < pageCount && !disabled;

  return (
    <nav aria-label="Pagination" className={cn('flex items-center justify-between gap-4', className)}>
      <p className="text-xs text-muted tabular-nums">
        {total === 0 ? 'No results' : `Showing ${first}–${last} of ${total}`}
      </p>
      <div className="flex items-center gap-2">
        <Button
          variant="secondary"
          size="sm"
          onClick={() => onPageChange(page - 1)}
          disabled={!canPrev}
          aria-label="Previous page"
        >
          <ChevronLeft aria-hidden="true" className="h-3.5 w-3.5" />
          Previous
        </Button>
        <span className="text-xs tabular-nums text-muted">
          Page {page + 1} of {pageCount}
        </span>
        <Button
          variant="secondary"
          size="sm"
          onClick={() => onPageChange(page + 1)}
          disabled={!canNext}
          aria-label="Next page"
        >
          Next
          <ChevronRight aria-hidden="true" className="h-3.5 w-3.5" />
        </Button>
      </div>
    </nav>
  );
}
