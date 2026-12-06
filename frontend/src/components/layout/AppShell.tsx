import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import { useLocation } from 'react-router-dom';
import { getPageMeta } from '../../app/routes';
import { useAsync, type AsyncState } from '../../state/useAsync';
import { useDocumentTitle } from '../../state/useDocumentTitle';
import { api } from '../../services/api/endpoints';
import type { HealthResponse, ProvidersResponse } from '../../types/api';
import { BackendStatusBanner, useBackendConnection, type BackendConnection } from './BackendStatus';
import { MobileNav } from './MobileNav';
import { Sidebar } from './Sidebar';
import { Topbar } from './Topbar';
import { cn } from '../../utils/utils';

interface ShellContextValue {
  collapsed: boolean;
  toggleCollapsed: () => void;
  setMobileOpen: (open: boolean) => void;
  /** Client-side filter applied to the audits returned by GET /api/audits. */
  auditQuery: string;
  setAuditQuery: (value: string) => void;
  registerRefresh: (handler: (() => void) | null) => void;
  refresh: () => void;
  providers: AsyncState<ProvidersResponse>;
  connection: BackendConnection;
}

const ShellContext = createContext<ShellContextValue | null>(null);

export function useShell(): ShellContextValue {
  const context = useContext(ShellContext);
  if (!context) throw new Error('useShell must be used within an AppShell');
  return context;
}

/**
 * Registers the current page's reload handler so the Topbar Refresh button
 * re-runs the page's data load.
 */
export function usePageRefresh(handler: () => void): void {
  const { registerRefresh } = useShell();
  const handlerRef = useRef(handler);
  handlerRef.current = handler;

  useEffect(() => {
    const stable = () => handlerRef.current();
    registerRefresh(stable);
    return () => registerRefresh(null);
  }, [registerRefresh]);
}

export function AppShell({ children }: { children: ReactNode }): JSX.Element {
  const [collapsed, setCollapsed] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);
  const [auditQuery, setAuditQuery] = useState('');
  const refreshRef = useRef<(() => void) | null>(null);
  const location = useLocation();

  const meta = getPageMeta(location.pathname);
  useDocumentTitle(meta.title);

  const providers = useAsync((signal) => api.providers(signal), []);
  const health = useAsync<HealthResponse>((signal) => api.health(signal), []);
  const connection = useBackendConnection(health);
  const wasOffline = useRef(false);

  // When the API becomes reachable again, refresh the shell data and the
  // current page's loader so the user does not have to retry manually.
  useEffect(() => {
    if (connection.status === 'offline' || connection.status === 'degraded') {
      wasOffline.current = true;
      return;
    }
    if (connection.status === 'online' && wasOffline.current) {
      wasOffline.current = false;
      providers.refresh();
      refreshRef.current?.();
    }
  }, [connection.status, providers.refresh]);

  const registerRefresh = useCallback((handler: (() => void) | null) => {
    refreshRef.current = handler;
  }, []);

  const refresh = useCallback(() => {
    refreshRef.current?.();
  }, []);

  const toggleCollapsed = useCallback(() => setCollapsed((value) => !value), []);

  // Close the mobile drawer whenever the route changes.
  useEffect(() => {
    setMobileOpen(false);
  }, [location.pathname]);

  const value = useMemo<ShellContextValue>(
    () => ({
      collapsed,
      toggleCollapsed,
      setMobileOpen,
      auditQuery,
      setAuditQuery,
      registerRefresh,
      refresh,
      providers,
      connection,
    }),
    [collapsed, toggleCollapsed, auditQuery, registerRefresh, refresh, providers, connection],
  );

  return (
    <ShellContext.Provider value={value}>
      <div className="relative min-h-screen bg-background">
        <div
          className="pointer-events-none fixed inset-0 bg-hero-mesh opacity-[0.14] dark:opacity-30"
          aria-hidden="true"
        />
        <div
          className="pointer-events-none fixed inset-0 bg-grid opacity-[0.06] dark:opacity-[0.12]"
          aria-hidden="true"
        />
        <a
          href="#content"
          className="sr-only focus:not-sr-only focus:absolute focus:left-3 focus:top-3 focus:z-50 focus:rounded-lg focus:border focus:border-border focus:bg-card focus:px-4 focus:py-2 focus:text-sm focus:text-foreground"
        >
          Skip to content
        </a>
        <Sidebar collapsed={collapsed} onToggleCollapsed={toggleCollapsed} />
        <MobileNav open={mobileOpen} onClose={() => setMobileOpen(false)} />
        <div className={cn('relative z-10 flex min-h-screen flex-col transition-[padding] duration-200 ease-spring lg:pl-[16.5rem]', collapsed && 'lg:pl-[4.5rem]')}>
          <Topbar />
          <main id="content" className="flex-1 px-4 py-5 sm:px-6 lg:px-8 lg:py-7">
            <div className="mx-auto w-full max-w-[88rem] space-y-5">
              <BackendStatusBanner connection={connection} />
              {children}
            </div>
          </main>
        </div>
      </div>
    </ShellContext.Provider>
  );
}
