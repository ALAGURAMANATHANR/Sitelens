import { ScanSearch } from 'lucide-react';
import { cn } from '../../utils/utils';

export interface SiteLensLogoProps {
  /** Hide the wordmark and render the icon mark only. */
  compact?: boolean;
  className?: string;
  wordmarkClassName?: string;
}

/**
 * SiteLens brand lockup: a gradient lens mark plus the wordmark.
 * The mark is decorative here; the accessible name comes from the wordmark.
 */
export function SiteLensLogo({ compact = false, className, wordmarkClassName }: SiteLensLogoProps): JSX.Element {
  return (
    <span className={cn('inline-flex items-center gap-2.5', className)}>
      <span className="relative flex h-9 w-9 shrink-0 items-center justify-center overflow-hidden rounded-xl bg-primary text-primary-foreground shadow-glow ring-1 ring-primary/10">
        <span aria-hidden="true" className="absolute inset-0 bg-primary-foreground/10" />
        <ScanSearch aria-hidden="true" className="relative h-5 w-5" />
      </span>
      {!compact && (
        <span className={cn('min-w-0 leading-none', wordmarkClassName)}>
          <span className="block truncate text-[1.05rem] font-bold tracking-tight">
            Site<span className="text-primary">Lens</span>
          </span>
          <span className="mt-1 block text-[0.6rem] font-semibold uppercase tracking-[0.2em] opacity-60">
            Analyze · Optimize · Rank
          </span>
        </span>
      )}
    </span>
  );
}
