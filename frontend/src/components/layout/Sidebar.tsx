import { ArrowUpRight, PanelLeftClose, PanelLeftOpen, Sparkles } from 'lucide-react';
import { Link, NavLink } from 'react-router-dom';
import { NAV_ITEMS, type NavGroup } from '../../app/routes';
import { SiteLensLogo } from '../brand/SiteLensLogo';
import { cn } from '../../utils/utils';

export interface SidebarProps {
  collapsed: boolean;
  onToggleCollapsed: () => void;
}

const GROUPS: Array<{ id: NavGroup; label: string }> = [
  { id: 'workspace', label: 'Workspace' },
  { id: 'tools', label: 'Intelligence' },
  { id: 'account', label: 'Account' },
];

/** Persistent desktop sidebar (icon rail when collapsed). Hidden below lg. */
export function Sidebar({ collapsed, onToggleCollapsed }: SidebarProps): JSX.Element {
  return (
    <aside
      aria-label="Primary navigation"
      className={cn(
        'fixed inset-y-0 left-0 z-40 hidden flex-col overflow-hidden border-r border-sidebar-border bg-sidebar text-sidebar-text shadow-[inset_-1px_0_0_rgba(17,24,39,0.025)] lg:flex',
        collapsed ? 'w-[4.5rem]' : 'w-[16.5rem]',
      )}
    >
      <div
        className="pointer-events-none absolute inset-x-0 top-0 h-48 bg-primary/5 opacity-60 blur-3xl"
        aria-hidden="true"
      />
      <div className={cn('relative flex h-16 items-center border-b border-sidebar-border px-4', collapsed && 'justify-center px-2')}>
        <Link
          to="/dashboard"
          className="rounded-xl focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ring)]"
          aria-label="SiteLens dashboard"
        >
          <SiteLensLogo compact={collapsed} />
        </Link>
      </div>

      <nav className="scrollbar-thin relative flex-1 overflow-y-auto px-3 py-4">
        {GROUPS.map((group) => {
          const items = NAV_ITEMS.filter((item) => item.group === group.id);
          if (items.length === 0) return null;
          return (
            <div key={group.id} className="mb-5 last:mb-0">
              {!collapsed && (
                <p className="mb-2 px-3 text-[0.56rem] font-bold uppercase tracking-[0.24em] text-sidebar-muted/65">
                  {group.label}
                </p>
              )}
              <div className="space-y-1">
                {items.map((item) => (
                  <NavLink
                    key={item.to}
                    to={item.to}
                    end={item.end}
                    title={collapsed ? item.label : undefined}
                    className={({ isActive }) =>
                      cn(
                        'group relative flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium transition-all duration-200 ease-spring focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ring)]',
                        isActive
                          ? 'border border-[#8B5CF6]/40 bg-[#8B5CF6]/15 font-semibold text-white shadow-[0_0_22px_-10px_rgba(139,92,246,0.8)] after:absolute after:right-3 after:top-1/2 after:h-1.5 after:w-1.5 after:-translate-y-1/2 after:rounded-full after:bg-[#A78BFA] after:shadow-[0_0_10px_2px_rgba(139,92,246,0.7)] after:content-[\'\']'
                          : 'text-sidebar-muted hover:bg-surface-elevated hover:text-sidebar-text',
                        collapsed && 'justify-center px-2',
                      )
                    }
                  >
                    <item.icon aria-hidden="true" className="h-[1.05rem] w-[1.05rem] shrink-0" />
                    {collapsed ? (
                      <span className="sr-only">{item.label}</span>
                    ) : (
                      <span className="min-w-0 flex-1 truncate">{item.label}</span>
                    )}
                  </NavLink>
                ))}
              </div>
            </div>
          );
        })}
      </nav>

      {!collapsed && (
        <div className="relative mx-3 mb-3 overflow-hidden rounded-2xl border border-sidebar-border bg-sidebar-card p-3.5 shadow-[inset_0_1px_0_rgba(255,255,255,0.05)]">
          <div className="pointer-events-none absolute -right-8 -top-10 h-24 w-24 rounded-full bg-primary/20 blur-2xl" aria-hidden="true" />
          <div className="relative mb-2 flex items-center gap-2 text-[0.64rem] font-bold uppercase tracking-[0.16em] text-sidebar-muted">
            <Sparkles aria-hidden="true" className="h-3.5 w-3.5 text-primary" />
            SiteLens insight
          </div>
          <p className="relative text-xs leading-relaxed text-sidebar-muted">
            Run a fresh audit to uncover broken links, missing metadata and crawl blockers.
          </p>
          <Link
            to="/audits/new"
            className="relative mt-3 inline-flex items-center gap-1.5 text-xs font-semibold text-primary transition-colors hover:text-muted"
          >
            Start an audit
            <ArrowUpRight aria-hidden="true" className="h-3.5 w-3.5" />
          </Link>
        </div>
      )}

      <div className={cn('relative border-t border-sidebar-border p-3', collapsed && 'flex justify-center')}>
        <button
          type="button"
          onClick={onToggleCollapsed}
          aria-pressed={collapsed}
          aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
          className={cn(
            'inline-flex h-9 items-center gap-2 rounded-xl px-2 text-xs text-sidebar-muted transition-colors hover:bg-surface-elevated hover:text-sidebar-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ring)]',
            collapsed && 'justify-center',
          )}
        >
          {collapsed ? (
            <PanelLeftOpen aria-hidden="true" className="h-4 w-4" />
          ) : (
            <>
              <PanelLeftClose aria-hidden="true" className="h-4 w-4" />
              <span>Collapse menu</span>
            </>
          )}
        </button>
      </div>
    </aside>
  );
}
