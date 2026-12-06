import { cn } from '../../utils/utils';

interface SpinnerProps {
  className?: string;
  /** Accessible label; defaults to "Loading". */
  label?: string;
}

export function Spinner({ className, label = 'Loading' }: SpinnerProps): JSX.Element {
  return (
    <svg
      role="status"
      aria-label={label}
      className={cn('h-4 w-4 animate-spin', className)}
      viewBox="0 0 24 24"
      fill="none"
    >
      <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4" />
      <path
        className="opacity-75"
        fill="currentColor"
        d="M4 12a8 8 0 0 1 8-8V4a8 8 0 0 0-8 8h4Z"
      />
    </svg>
  );
}
