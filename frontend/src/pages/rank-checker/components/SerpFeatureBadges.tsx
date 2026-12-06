import type { SerpFeature } from '../../../types/api';
import { Badge } from '../../../components/ui/badge';

export interface SerpFeatureBadgesProps {
  features: SerpFeature[];
  /** Maximum badges before collapsing the remainder into a count. */
  limit?: number;
  emptyLabel?: string;
}

/**
 * Compact SERP-surface badges. Feature keys are stable API values; labels come from
 * the backend so the UI never invents a provider-specific name.
 */
export function SerpFeatureBadges({
  features,
  limit = 4,
  emptyLabel = 'No features observed',
}: SerpFeatureBadgesProps): JSX.Element {
  if (features.length === 0) {
    return <span className="text-xs text-muted">{emptyLabel}</span>;
  }

  const visible = features.slice(0, limit);
  const hidden = features.length - visible.length;

  return (
    <span className="flex flex-wrap items-center gap-1" aria-label="SERP features">
      {visible.map((feature) => (
        <Badge
          key={feature.key}
          variant="neutral"
          className="px-1.5 py-0 text-[10px] font-medium"
          title={feature.key}
        >
          {feature.label}
        </Badge>
      ))}
      {hidden > 0 && (
        <span
          className="text-[10px] text-muted"
          title={features
            .slice(limit)
            .map((feature) => feature.label)
            .join(', ')}
        >
          +{hidden}
        </span>
      )}
    </span>
  );
}
