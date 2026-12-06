import type { ReactNode } from 'react';
import { cn } from '../../utils/utils';

export interface PageHeaderProps {
  title: string;
  description?: ReactNode;
  actions?: ReactNode;
  className?: string;
  /** Small uppercase label above the title. */
  eyebrow?: string;
}

/** Consistent page heading: optional eyebrow, title, description and page actions. */
export function PageHeader({ title, description, actions, className, eyebrow }: PageHeaderProps): JSX.Element {
  return (
    <header className={cn('flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between', className)}>
      <div className="min-w-0 space-y-1.5">
        {eyebrow && (
          <p className="text-[0.62rem] font-bold uppercase tracking-[0.22em] text-primary">{eyebrow}</p>
        )}
        <h1 className="text-balance text-2xl font-semibold tracking-[-0.025em] text-foreground sm:text-[1.85rem]">{title}</h1>
        {description && <div className="max-w-3xl text-sm leading-relaxed text-muted">{description}</div>}
      </div>
      {actions && <div className="flex flex-wrap items-center gap-2">{actions}</div>}
    </header>
  );
}
