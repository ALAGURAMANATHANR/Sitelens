import { forwardRef, type InputHTMLAttributes } from 'react';
import { cn } from '../../utils/utils';

export interface InputProps extends InputHTMLAttributes<HTMLInputElement> {
  invalid?: boolean;
}

export const Input = forwardRef<HTMLInputElement, InputProps>(function Input(
  { className, invalid = false, ...props },
  ref,
) {
  return (
    <input
      ref={ref}
      aria-invalid={invalid || undefined}
      className={cn(
        'h-10 w-full rounded-xl border border-border/80 bg-surface/50 px-3 text-sm text-foreground shadow-[inset_0_1px_0_rgba(255,255,255,0.03)] transition-all duration-200 ease-spring placeholder:text-muted/75 hover:border-primary/55 hover:bg-surface/70 focus-visible:border-primary focus-visible:bg-surface/70 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ring)] focus-visible:ring-offset-2 focus-visible:ring-offset-background disabled:opacity-50',
        invalid && 'border-danger focus-visible:border-danger',
        className,
      )}
      {...props}
    />
  );
});
