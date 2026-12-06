import type { HTMLAttributes, ReactNode } from 'react';
import { cn } from '../../utils/utils';

export interface CardProps extends HTMLAttributes<HTMLDivElement> {
  children?: ReactNode;
}

export function Card({ className, children, ...props }: CardProps): JSX.Element {
  return (
    <div
      className={cn('glass-card min-w-0 rounded-2xl', className)}
      {...props}
    >
      {children}
    </div>
  );
}

export interface CardHeaderProps extends HTMLAttributes<HTMLDivElement> {
  children?: ReactNode;
}

/**
 * Card header. Children are the layout, so callers compose their own
 * `<CardTitle>` / `<CardDescription>` and optionally pass their own `className`
 * to switch from a stacked to a split header row.
 */
export function CardHeader({ className, children, ...props }: CardHeaderProps): JSX.Element {
  return (
    <div
      className={cn('flex flex-col gap-1 border-b border-border/80 px-4 py-3.5', className)}
      {...props}
    >
      {children}
    </div>
  );
}

export interface CardTitleProps extends HTMLAttributes<HTMLHeadingElement> {
  children?: ReactNode;
}

export function CardTitle({ className, children, ...props }: CardTitleProps): JSX.Element {
  return (
    <h2 className={cn('text-sm font-semibold tracking-tight text-foreground', className)} {...props}>
      {children}
    </h2>
  );
}

export interface CardDescriptionProps extends HTMLAttributes<HTMLParagraphElement> {
  children?: ReactNode;
}

export function CardDescription({ className, children, ...props }: CardDescriptionProps): JSX.Element {
  return (
    <p className={cn('text-sm text-muted', className)} {...props}>
      {children}
    </p>
  );
}

export interface CardContentProps extends HTMLAttributes<HTMLDivElement> {
  children?: ReactNode;
}

export function CardContent({ className, children, ...props }: CardContentProps): JSX.Element {
  return (
    <div className={cn('px-4 py-4', className)} {...props}>
      {children}
    </div>
  );
}

export interface CardFooterProps extends HTMLAttributes<HTMLDivElement> {
  children?: ReactNode;
}

export function CardFooter({ className, children, ...props }: CardFooterProps): JSX.Element {
  return (
    <div className={cn('flex items-center gap-2 border-t border-border/80 px-4 py-3', className)} {...props}>
      {children}
    </div>
  );
}
