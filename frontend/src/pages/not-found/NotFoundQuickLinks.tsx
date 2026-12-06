import { ClipboardCheck, FileBarChart, LayoutDashboard, Search } from 'lucide-react';
import { Link } from 'react-router-dom';

const LINKS = [
  { to: '/dashboard', label: 'Dashboard', description: 'Site health overview', icon: LayoutDashboard },
  { to: '/audits/new', label: 'Site audit', description: 'Crawl a URL for issues', icon: ClipboardCheck },
  { to: '/rank-checker', label: 'Rank checker', description: 'Measured keyword positions', icon: Search },
  { to: '/reports', label: 'Reports', description: 'Export stored results', icon: FileBarChart },
] as const;

/** Quick destinations shown on the 404 page. */
export function NotFoundQuickLinks(): JSX.Element {
  return (
    <nav aria-label="Helpful destinations" className="grid gap-3 sm:grid-cols-2">
      {LINKS.map((item) => (
        <Link
          key={item.to}
          to={item.to}
          className="group rounded-xl border border-border bg-surface/60 p-4 transition-colors hover:border-primary/40 hover:bg-surface focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ring)]"
        >
          <span className="inline-flex h-9 w-9 items-center justify-center rounded-lg bg-primary/10 text-primary">
            <item.icon aria-hidden="true" className="h-4 w-4" />
          </span>
          <p className="mt-3 text-sm font-semibold text-foreground group-hover:text-primary">{item.label}</p>
          <p className="mt-1 text-xs leading-relaxed text-muted">{item.description}</p>
        </Link>
      ))}
    </nav>
  );
}
