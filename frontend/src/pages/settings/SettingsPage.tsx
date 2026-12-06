import { getBaseUrl } from '../../services/api/client';
import { APP_NAME, APP_VERSION, README_PATH } from '../../utils/appInfo';
import { usePageRefresh, useShell } from '../../components/layout/AppShell';
import { PageHeader } from '../../components/layout/PageHeader';
import { useTheme, type ThemePreference } from '../../app/providers/ThemeProvider';
import { Badge } from '../../components/ui/badge';
import { Card, CardContent, CardHeader, CardTitle } from '../../components/ui/card';
import { ErrorState } from '../../components/ui/error-state';
import { Skeleton } from '../../components/ui/skeleton';
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from '../../components/ui/table';
import { cn } from '../../utils/utils';

const THEME_OPTIONS: Array<{ value: ThemePreference; label: string; description: string }> = [
  { value: 'light', label: 'Light', description: 'Always use the light theme.' },
  { value: 'dark', label: 'Dark', description: 'Always use the dark theme.' },
  { value: 'system', label: 'System', description: 'Follow your operating system setting.' },
];

export function SettingsPage(): JSX.Element {
  const { preference, resolvedTheme, setPreference } = useTheme();
  const { providers, refresh } = useShell();
  usePageRefresh(refresh);

  const providerRows = providers.data
    ? [
        [providers.data.openai.displayName, providers.data.openai],
        [providers.data.dataForSeo.displayName, providers.data.dataForSeo],
        [providers.data.serpApi.displayName, providers.data.serpApi],
        [providers.data.pageSpeed.displayName, providers.data.pageSpeed],
        [providers.data.database.displayName, providers.data.database],
      ] as const
    : [];

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Account"
        title="Workspace settings"
        description="Appearance, provider configuration status and environment information."
      />

      <Card>
        <CardHeader>
          <CardTitle>Appearance</CardTitle>
          <p className="text-sm text-muted">
            Stored locally as <span className="font-mono text-xs">localStorage['sitelens.theme']</span> and applied
            instantly — no page reload.
          </p>
        </CardHeader>
        <CardContent>
          <fieldset>
            <legend className="sr-only">Theme preference</legend>
            <div className="grid gap-2 sm:grid-cols-3">
              {THEME_OPTIONS.map((option) => {
                const selected = preference === option.value;
                return (
                  <label
                    key={option.value}
                    className={cn(
                      'flex cursor-pointer flex-col gap-1 rounded border p-3 transition-colors',
                      selected ? 'border-primary bg-surface' : 'border-border hover:bg-surface',
                    )}
                  >
                    <span className="flex items-center gap-2">
                      <input
                        type="radio"
                        name="theme-preference"
                        value={option.value}
                        checked={selected}
                        onChange={() => setPreference(option.value)}
                        className="h-4 w-4 accent-[var(--primary)]"
                      />
                      <span className="text-sm font-medium text-foreground">{option.label}</span>
                    </span>
                    <span className="pl-6 text-xs text-muted">{option.description}</span>
                  </label>
                );
              })}
            </div>
          </fieldset>
          <p className="mt-3 text-xs text-muted">
            Currently rendering the <span className="font-medium text-foreground">{resolvedTheme}</span> theme.
          </p>
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>Providers</CardTitle>
          <p className="text-sm text-muted">
            Provider credentials live on the backend only. When a provider is not configured its metrics are left
            empty rather than faked. SerpApi returns measured Google organic rankings, DataForSEO returns measured
            domain metrics, and OpenAI returns clearly labelled estimates. SerpApi does not provide backlink or
            domain-authority data.
          </p>
        </CardHeader>
        <CardContent>
          {providers.status === 'error' && providers.data === null ? (
            providers.error ? (
              <ErrorState error={providers.error} onRetry={refresh} compact />
            ) : (
              <p className="text-sm text-muted">Provider status could not be loaded.</p>
            )
          ) : providers.status === 'loading' && providers.data === null ? (
            <div className="space-y-2">
              <Skeleton className="h-10 w-full" />
              <Skeleton className="h-10 w-full" />
              <Skeleton className="h-10 w-full" />
            </div>
          ) : (
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>Provider</TableHead>
                  <TableHead>Status</TableHead>
                  <TableHead>Notes</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {providerRows.map(([name, status]) => (
                  <TableRow key={name}>
                    <TableCell className="font-medium text-foreground">
                      <span className="flex flex-wrap items-center gap-2">
                        {name}
                        {status.estimates && <Badge variant="neutral">Estimate</Badge>}
                      </span>
                    </TableCell>
                    <TableCell>
                      <Badge variant={status.configured ? 'success' : 'warning'}>
                        {status.configured ? 'Configured' : 'Not configured'}
                      </Badge>
                    </TableCell>
                    <TableCell className="text-muted">{status.reason ?? '—'}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          )}
        </CardContent>
      </Card>

      <div className="grid gap-6 lg:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle>Backend</CardTitle>
            <p className="text-sm text-muted">
              All data comes from the backend API. Set <span className="font-mono text-xs">VITE_API_BASE_URL</span> to
              point the UI at a different instance.
            </p>
          </CardHeader>
          <CardContent>
            <p className="rounded border border-border bg-surface px-3 py-2 font-mono text-xs text-foreground">
              {getBaseUrl()}
            </p>
            <p className="mt-2 text-xs text-muted">
              Provider credentials (OpenAI, DataForSEO, PageSpeed) must never be placed in frontend environment
              variables.
            </p>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>About</CardTitle>
            <p className="text-sm text-muted">Version and setup information.</p>
          </CardHeader>
          <CardContent className="space-y-2 text-sm">
            <p className="flex items-center justify-between gap-3">
              <span className="text-muted">Application</span>
              <span className="text-foreground">{APP_NAME}</span>
            </p>
            <p className="flex items-center justify-between gap-3">
              <span className="text-muted">Version</span>
              <span className="font-mono text-xs text-foreground">{APP_VERSION}</span>
            </p>
            <p className="flex items-center justify-between gap-3">
              <span className="text-muted">Setup instructions</span>
              <a
                href={README_PATH}
                className="rounded text-primary hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ring)]"
              >
                {README_PATH}
              </a>
            </p>
          </CardContent>
        </Card>
      </div>
    </div>
  );
}
