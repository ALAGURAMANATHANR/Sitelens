import type { ButtonHTMLAttributes } from 'react';
import { cn } from '../../utils/utils';
import { Spinner } from './spinner';

export type ButtonVariant = 'default' | 'primary' | 'brand' | 'secondary' | 'ghost' | 'danger' | 'outline';
export type ButtonSize = 'sm' | 'md' | 'lg' | 'icon';

export interface ButtonVariantOptions {
  variant?: ButtonVariant;
  size?: ButtonSize;
  className?: string;
}

const BASE =
  'inline-flex items-center justify-center gap-2 whitespace-nowrap rounded-xl font-semibold transition-all duration-200 ease-spring ' +
  'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ring)] focus-visible:ring-offset-2 ' +
  'focus-visible:ring-offset-background disabled:pointer-events-none disabled:opacity-60';

const PRIMARY_ACTION =
  'bg-brand-gradient text-white shadow-glow hover:-translate-y-0.5 hover:brightness-110 hover:shadow-glow active:translate-y-0 active:brightness-95';

const VARIANT_CLASSES: Record<ButtonVariant, string> = {
  default: PRIMARY_ACTION,
  primary: PRIMARY_ACTION,
  brand: PRIMARY_ACTION,
  secondary:
    'border border-border bg-surface/60 text-foreground hover:-translate-y-0.5 hover:border-primary/55 hover:bg-surface hover:shadow-glow active:translate-y-0',
  ghost: 'text-muted hover:bg-surface hover:text-foreground',
  danger:
    'bg-danger text-danger-foreground shadow-sm hover:-translate-y-0.5 hover:brightness-110 hover:shadow-glow active:translate-y-0',
  outline:
    'border border-border bg-transparent text-foreground hover:-translate-y-0.5 hover:border-primary/60 hover:bg-primary/10 active:translate-y-0',
};

const SIZE_CLASSES: Record<ButtonSize, string> = {
  sm: 'h-8 px-3 text-xs',
  md: 'h-9 px-4 text-sm',
  lg: 'h-11 px-6 text-sm',
  icon: 'h-9 w-9 p-0',
};

/**
 * Class list for `<Link>`/`<a>` elements that should look like a button.
 * `cn` merges the caller's `className` last so it wins on conflicts.
 */
export function buttonVariants({ variant = 'default', size = 'md', className }: ButtonVariantOptions = {}): string {
  return cn(BASE, SIZE_CLASSES[size], VARIANT_CLASSES[variant], className);
}

export interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: ButtonVariant;
  size?: ButtonSize;
  /** Shows a spinner and disables the button while an action runs. */
  loading?: boolean;
}

export function Button({
  variant = 'default',
  size = 'md',
  className,
  type = 'button',
  loading = false,
  disabled,
  children,
  ...props
}: ButtonProps): JSX.Element {
  return (
    <button
      type={type}
      className={buttonVariants({ variant, size, className })}
      disabled={disabled || loading}
      aria-busy={loading || undefined}
      {...props}
    >
      {loading && <Spinner className="h-4 w-4" label="Working" />}
      {children}
    </button>
  );
}
