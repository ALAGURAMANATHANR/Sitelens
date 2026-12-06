import type { AuditCategory } from '../../../types/api';
import { Progress, toneForScore } from '../../../components/ui/progress';

export interface CategoryScoresProps {
  categories: AuditCategory[];
}

/** Per-category score bars (Titles & Headings, Meta, Content, …). */
export function CategoryScores({ categories }: CategoryScoresProps): JSX.Element {
  if (categories.length === 0) {
    return <p className="text-sm text-muted">No category scores were returned for this audit.</p>;
  }

  return (
    <ul className="space-y-4">
      {categories.map((category) => (
        <li key={category.key} className="space-y-1.5">
          <div className="flex items-baseline justify-between gap-3">
            <span className="text-sm font-medium text-foreground">{category.label}</span>
            <span className="text-sm tabular-nums text-muted">
              <span className="font-semibold text-foreground">{category.score}</span>
              <span className="text-xs"> / {category.maxScore}</span>
              <span className="ml-2 text-xs">weight {category.weight}</span>
            </span>
          </div>
          <Progress value={category.score} tone={toneForScore(category.score)} label={`${category.label} score`} />
        </li>
      ))}
    </ul>
  );
}
