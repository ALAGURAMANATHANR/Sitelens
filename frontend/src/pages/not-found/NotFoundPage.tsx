import { useEffect, useRef } from 'react';
import { ArrowLeft, Home } from 'lucide-react';
import { Link, useLocation } from 'react-router-dom';
import { SiteLensLogo } from '../../components/brand/SiteLensLogo';
import { buttonVariants } from '../../components/ui/button';
import { NotFoundAuditForm } from './NotFoundAuditForm';
import { NotFoundQuickLinks } from './NotFoundQuickLinks';

/**
 * Branded 404 for unknown client routes.
 *
 * SPA hosting (Vite/nginx) serves `index.html` for deep links so the app can
 * render this page. HTTP status for static hosts remains 200 unless an edge
 * layer maps unknown paths; the UI still presents a clear not-found state.
 */
export function NotFoundPage(): JSX.Element {
  const location = useLocation();
  const headingRef = useRef<HTMLHeadingElement>(null);

  useEffect(() => {
    headingRef.current?.focus();
    document.title = 'Page not found · SiteLens';
  }, [location.pathname]);

  return (
    <div className="mx-auto w-full max-w-3xl space-y-8 px-1 py-2 sm:py-4">
      <div className="flex items-center justify-between gap-4">
        <Link to="/" className="rounded-lg focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ring)]">
          <SiteLensLogo />
        </Link>
        <p className="text-[0.65rem] font-semibold uppercase tracking-[0.18em] text-muted">
          Analyze · Optimize · Rank
        </p>
      </div>

      <section
        aria-labelledby="not-found-heading"
        className="rounded-2xl border border-border bg-card/80 p-6 sm:p-8"
      >
        <p className="text-sm font-bold tabular-nums text-primary" aria-hidden="true">
          404
        </p>
        <h1
          id="not-found-heading"
          ref={headingRef}
          tabIndex={-1}
          className="mt-2 text-balance text-2xl font-black tracking-tight text-foreground sm:text-3xl"
        >
          This page isn’t in SiteLens
        </h1>
        <p className="mt-3 max-w-xl text-sm leading-relaxed text-muted sm:text-base">
          The route <span className="font-mono text-xs text-foreground">{location.pathname}</span> was
          not found. It may have been moved, renamed, or typed incorrectly.
        </p>

        <div className="mt-6 flex flex-wrap gap-3">
          <Link to="/" className={buttonVariants({ variant: 'brand', size: 'lg' })}>
            <Home aria-hidden="true" className="h-4 w-4" />
            Back to home
          </Link>
          <Link to="/dashboard" className={buttonVariants({ variant: 'outline', size: 'lg' })}>
            <ArrowLeft aria-hidden="true" className="h-4 w-4" />
            Open dashboard
          </Link>
        </div>
      </section>

      <section aria-labelledby="not-found-links-heading" className="space-y-4">
        <h2 id="not-found-links-heading" className="text-sm font-bold text-foreground">
          Go somewhere useful
        </h2>
        <NotFoundQuickLinks />
      </section>

      <section aria-labelledby="not-found-audit-heading" className="rounded-2xl border border-border bg-surface/50 p-5 sm:p-6">
        <h2 id="not-found-audit-heading" className="sr-only">
          Start an audit from this page
        </h2>
        <NotFoundAuditForm />
      </section>
    </div>
  );
}
