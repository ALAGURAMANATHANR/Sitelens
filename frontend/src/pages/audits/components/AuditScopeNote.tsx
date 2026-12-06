import type { AnalysisScope } from '../../../types/api';
import { Card, CardContent, CardHeader, CardTitle } from '../../../components/ui/card';
import { Badge } from '../../../components/ui/badge';

export interface AuditScopeNoteProps {
  scope: AnalysisScope;
}

interface FlagRowProps {
  label: string;
  performed: boolean;
  performedText: string;
  notPerformedText: string;
  description: string;
}

function FlagRow({ label, performed, performedText, notPerformedText, description }: FlagRowProps): JSX.Element {
  return (
    <li className="flex flex-wrap items-center gap-2">
      <span className="w-40 shrink-0 text-sm text-foreground">{label}</span>
      <Badge variant={performed ? 'success' : 'neutral'}>{performed ? performedText : notPerformedText}</Badge>
      <span className="text-xs text-muted">{description}</span>
    </li>
  );
}

/**
 * Prominent explanation of what the audit actually covered: static HTML only,
 * with browser rendering and PageSpeed Insights reported as performed or not.
 */
export function AuditScopeNote({ scope }: AuditScopeNoteProps): JSX.Element {
  return (
    <Card>
      <CardHeader>
        <CardTitle>How this audit was analysed</CardTitle>
        <p className="text-sm text-muted">
          Static HTML fetched over HTTP was analysed. Anything that only exists after client-side JavaScript
          runs is out of scope.
        </p>
      </CardHeader>
      <CardContent className="space-y-4">
        <ul className="space-y-2">
          <FlagRow
            label="Static HTML"
            performed={scope.staticHtml}
            performedText="Analysed"
            notPerformedText="Not analysed"
            description="The HTML document as returned by the server."
          />
          <FlagRow
            label="Browser rendering"
            performed={scope.browserRendering}
            performedText="Performed"
            notPerformedText="Not performed"
            description="A headless browser rendered the page and its DOM."
          />
          <FlagRow
            label="PageSpeed Insights"
            performed={scope.pageSpeedInsights}
            performedText="Performed"
            notPerformedText="Not performed"
            description="Google PageSpeed Insights provided runtime performance data."
          />
        </ul>

        {scope.limitations.length > 0 && (
          <div className="rounded border border-border bg-surface p-3">
            <p className="mb-1 text-xs font-semibold uppercase tracking-wide text-muted">Limitations</p>
            <ul className="list-disc space-y-1 pl-4 text-sm text-muted">
              {scope.limitations.map((limitation) => (
                <li key={limitation}>{limitation}</li>
              ))}
            </ul>
          </div>
        )}

        <p className="text-xs text-muted">
          Findings that require rendering or an external service are shown as “Not performed” and are never
          presented as verified results.
        </p>
      </CardContent>
    </Card>
  );
}
