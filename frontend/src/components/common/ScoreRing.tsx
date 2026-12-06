import { toneForScore } from '../ui/progress';
import { cn } from '../../utils/utils';

const STROKE_BY_TONE = {
  primary: 'stroke-primary',
  success: 'stroke-success',
  warning: 'stroke-warning',
  danger: 'stroke-danger',
} as const;

export interface ScoreRingProps {
  /** 0–100, or `null` when no score exists yet. */
  score: number | null;
  size?: number;
  strokeWidth?: number;
  label?: string;
  className?: string;
}

/** Circular score gauge rendered as inline SVG with token-driven colors. */
export function ScoreRing({
  score,
  size = 128,
  strokeWidth = 10,
  label = 'SEO score',
  className,
}: ScoreRingProps): JSX.Element {
  const radius = (size - strokeWidth) / 2;
  const circumference = 2 * Math.PI * radius;
  const normalized = score === null ? 0 : Math.max(0, Math.min(100, score));
  const dash = (normalized / 100) * circumference;
  const strokeClass = score === null ? 'stroke-border' : STROKE_BY_TONE[toneForScore(score)];

  return (
    <div className={cn('relative inline-flex items-center justify-center', className)}>
      <svg
        width={size}
        height={size}
        viewBox={`0 0 ${size} ${size}`}
        role="img"
        aria-label={`${label}: ${score === null ? 'not available' : `${score} out of 100`}`}
      >
        <circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="none"
          strokeWidth={strokeWidth}
          className="stroke-surface"
        />
        <circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="none"
          strokeWidth={strokeWidth}
          strokeLinecap="round"
          strokeDasharray={`${dash} ${Math.max(circumference - dash, 0)}`}
          transform={`rotate(-90 ${size / 2} ${size / 2})`}
          className={strokeClass}
        />
      </svg>
      <div className="absolute inset-0 flex flex-col items-center justify-center">
        <span className="text-3xl font-semibold tabular-nums text-foreground">{score ?? '—'}</span>
        <span className="text-xs text-muted">out of 100</span>
      </div>
    </div>
  );
}
