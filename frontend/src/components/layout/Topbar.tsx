import { Check, LogOut, Menu, Monitor, Moon, Plus, RefreshCw, Search, Sun } from 'lucide-react';
import type { LucideIcon } from 'lucide-react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { getPageMeta, showsAuditSearch } from '../../app/routes';
import { useTheme, type ThemePreference } from '../../app/providers/ThemeProvider';
import { useAuth } from '../../state/auth/AuthProvider';
import { useShell } from './AppShell';
import { cn } from '../../utils/utils';
import { Button, buttonVariants } from '../ui/button';
import { DropdownMenu, DropdownMenuItem } from '../ui/dropdown-menu';
import { Input } from '../ui/input';
import { Breadcrumbs } from './Breadcrumbs';

const THEME_OPTIONS: Array<{ value: ThemePreference; label: string; icon: LucideIcon }> = [
  { value: 'light', label: 'Light', icon: Sun },
  { value: 'dark', label: 'Dark', icon: Moon },
  { value: 'system', label: 'System', icon: Monitor },
];

/** Theme selector: accessible menu with `menuitemradio` + `aria-checked`. */
export function ThemeToggle(): JSX.Element {
  const { preference, resolvedTheme, setPreference } = useTheme();
  const TriggerIcon = resolvedTheme === 'dark' ? Moon : Sun;

  return (
    <DropdownMenu
      label="Theme"
      align="end"
      trigger={(props) => (
        <button
          {...props}
          aria-label={`Theme: ${preference}. Change theme`}
          title={`Theme: ${preference}`}
          className={cn(
            'inline-flex h-10 w-10 items-center justify-center rounded-xl border border-border bg-surface/50 text-muted transition-all duration-200 ease-spring hover:border-primary/40 hover:bg-surface-elevated hover:text-foreground hover:shadow-glow',
            'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ring)] focus-visible:ring-offset-2 focus-visible:ring-offset-background',
          )}
        >
          <TriggerIcon aria-hidden="true" className="h-4 w-4" />
        </button>
      )}
    >
      {THEME_OPTIONS.map((option) => (
        <DropdownMenuItem
          key={option.value}
          role="menuitemradio"
          checked={preference === option.value}
          onClick={() => setPreference(option.value)}
        >
          <option.icon aria-hidden="true" className="h-4 w-4" />
          <span>{option.label}</span>
          {preference === option.value && (
            <Check aria-hidden="true" className="ml-auto h-3.5 w-3.5 text-primary" />
          )}
        </DropdownMenuItem>
      ))}
    </DropdownMenu>
  );
}

/** Compact backend + provider status chip (health check and `GET /api/providers`). */
function ProviderChip(): JSX.Element {
  const { providers, connection } = useShell();
  const data = providers.data;
  const entries = data
    ? [
        [data.openai.displayName, data.openai],
        [data.dataForSeo.displayName, data.dataForSeo],
        [data.serpApi.displayName, data.serpApi],
        [data.pageSpeed.displayName, data.pageSpeed],
        [data.database.displayName, data.database],
      ] as const
    : [];
  const configured = entries.filter(([, status]) => status.configured).length;
  const total = entries.length;

  const providerTone =
    providers.status === 'loading' || total === 0
      ? 'bg-muted'
      : providers.status === 'error'
        ? 'bg-danger'
        : configured === total
          ? 'bg-success'
          : 'bg-warning';

  const providerLabel =
    providers.status === 'loading'
      ? 'Loading providers…'
      : providers.status === 'error'
        ? 'Providers unavailable'
        : `${configured}/${total} providers`;

  const connectionLabel =
    connection.status === 'offline'
      ? connection.retryIn !== null
        ? `Backend offline · retry in ${connection.retryIn}s`
        : 'Backend offline'
      : connection.status === 'connecting'
        ? connection.attempt > 0
          ? 'Reconnecting…'
          : 'Connecting…'
        : connection.status === 'degraded'
          ? 'Backend degraded'
          : null;

  const tone =
    connection.status === 'offline'
      ? 'bg-danger'
      : connection.status === 'degraded'
        ? 'bg-warning'
        : connection.status === 'connecting'
          ? 'bg-primary'
          : providerTone;
  const label = connectionLabel ?? providerLabel;
  const isBusy = connection.status === 'connecting' || providers.status === 'loading';

  return (
    <Link
      to="/settings"
      title={entries
        .map(([name, status]) => `${name}: ${status.configured ? 'configured' : 'not configured'}${status.estimates ? ' (estimates)' : ''}`)
        .join('\n')}
      className="glass-panel inline-flex h-10 items-center gap-2 rounded-xl px-3 text-xs font-medium text-muted transition-all duration-200 ease-spring hover:border-primary/40 hover:bg-surface-elevated hover:text-foreground hover:shadow-glow focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ring)]"
    >
      <span
        aria-hidden="true"
        className={cn('h-2 w-2 shrink-0 rounded-full', tone, isBusy && 'animate-soft-pulse')}
      />
      <span className="hidden xl:inline">{label}</span>
      <span className="sr-only">{label} — open settings</span>
    </Link>
  );
}

export function Topbar(): JSX.Element {
  const location = useLocation();
  const navigate = useNavigate();
  const meta = getPageMeta(location.pathname);
  const { setMobileOpen, auditQuery, setAuditQuery, refresh } = useShell();
  const { user, logout } = useAuth();
  const searchEnabled = showsAuditSearch(location.pathname);

  const onLogout = async () => {
    await logout();
    navigate('/login', { replace: true });
  };

  return (
    <header className="app-topbar sticky top-0 z-30 border-b border-border/80">
      <div className="flex min-h-16 items-center gap-3 px-4 sm:px-6 lg:px-8">
        <button
          type="button"
          onClick={() => setMobileOpen(true)}
          aria-label="Open navigation"
          className="inline-flex h-10 w-10 items-center justify-center rounded-xl border border-border bg-surface/50 text-muted transition-all duration-200 ease-spring hover:border-primary/40 hover:bg-surface-elevated hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ring)] lg:hidden"
        >
          <Menu aria-hidden="true" className="h-4 w-4" />
        </button>

        <div className="min-w-0">
          <p className="truncate text-sm font-semibold text-foreground">{meta.title}</p>
          <Breadcrumbs items={meta.crumbs} className="hidden sm:block" />
        </div>

        {searchEnabled && (
          <div className="relative ml-auto hidden w-full max-w-xs md:block">
            <Search aria-hidden="true" className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-muted" />
            <Input
              type="search"
              value={auditQuery}
              onChange={(event) => setAuditQuery(event.target.value)}
              aria-label="Filter the loaded audits by URL"
              placeholder="Filter audits by URL…"
              title="Client-side filter over the audits returned by GET /api/audits"
              className="h-10 bg-surface/50 pl-9"
            />
          </div>
        )}

        <div className={cn('flex items-center gap-2', !searchEnabled && 'ml-auto')}>
          <ProviderChip />
          <Link
            to="/audits/new"
            className={buttonVariants({ variant: 'brand', size: 'sm', className: 'hidden h-10 sm:inline-flex' })}
          >
            <Plus aria-hidden="true" className="h-4 w-4" />
            New audit
          </Link>
          <Button
            variant="secondary"
            size="icon"
            onClick={refresh}
            aria-label="Refresh data"
            title="Refresh data"
          >
            <RefreshCw aria-hidden="true" className="h-4 w-4" />
          </Button>
          <ThemeToggle />
          {user && (
            <div className="hidden items-center gap-2 sm:flex">
              <span className="max-w-[10rem] truncate text-xs text-muted" title={user.email}>
                {user.email}
              </span>
              <Button
                variant="ghost"
                size="icon"
                onClick={() => void onLogout()}
                aria-label="Sign out"
                title="Sign out"
              >
                <LogOut aria-hidden="true" className="h-4 w-4" />
              </Button>
            </div>
          )}
        </div>
      </div>
    </header>
  );
}
