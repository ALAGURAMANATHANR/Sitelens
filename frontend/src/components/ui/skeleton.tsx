import type { HTMLAttributes } from 'react';
import { cn } from '../../utils/utils';

export function Skeleton({ className, ...props }: HTMLAttributes<HTMLDivElement>): JSX.Element {
  return <div aria-hidden="true" className={cn('animate-pulse rounded-lg bg-surface/80', className)} {...props} />;
}
