import { useEffect, useRef } from 'react';
import { NavLink } from 'react-router-dom';
import { X } from 'lucide-react';
import { NAV_ITEMS, type NavGroup } from '../../app/routes';
import { SiteLensLogo } from '../brand/SiteLensLogo';
import { cn } from '../../utils/utils';

export interface MobileNavProps {
  open: boolean;
  onClose: () => void;
}

const GROUPS: Array<{ id: NavGroup; label: string }> = [
  { id: 'workspace', label: 'Workspace' },
  { id: 'tools', label: 'Intelligence' },
  { id: 'account', label: 'Account' },
];

/** Off-canvas navigation drawer for viewports below lg. Escape / backdrop closes it. */
export function MobileNav({ open, onClose }: MobileNavProps): JSX.Element | null {
  const panelRef = useRef<HTMLDivElement | null>(null);
  const previouslyFocused = useRef<HTMLElement | null>(null);

  useEffect(() => {
    if (!open) return;
    previouslyFocused.current = document.activeElement as HTMLElement | null;

    const firstLink = panelRef.current?.querySelector<HTMLElement>('a, button');
    firstLink?.focus();

    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.preventDefault();
        onClose();
      }
    };
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('keydown', onKeyDown);
      previouslyFocused.current?.focus();
    };
  }, [open, onClose]);

  if (!open) return null;

  return (
    <div className="fixed inset-0 z-50 lg:hidden">
      <div className="absolute inset-0 bg-black/80 backdrop-blur-md" aria-hidden="true" onClick={onClose} />
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-label="Primary navigation"
        className="absolute inset-y-0 left-0 flex w-80 max-w-[88vw] flex-col border-r border-sidebar-border bg-sidebar text-sidebar-text shadow-2xl"
      >
        <div className="flex h-16 items-center justify-between border-b border-sidebar-border px-4">
          <SiteLensLogo />
          <button
            type="button"
            onClick={onClose}
            aria-label="Close navigation"
            className="inline-flex h-9 w-9 items-center justify-center rounded-xl text-sidebar-muted transition-colors hover:bg-surface-elevated hover:text-sidebar-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ring)]"
          >
            <X aria-hidden="true" className="h-4 w-4" />
          </button>
        </div>
        <nav className="scrollbar-thin flex-1 overflow-y-auto px-3 py-4">
          {GROUPS.map((group) => {
            const items = NAV_ITEMS.filter((item) => item.group === group.id);
            if (items.length === 0) return null;
            return (
              <div key={group.id} className="mb-5 last:mb-0">
                <p className="mb-2 px-3 text-[0.56rem] font-bold uppercase tracking-[0.24em] text-sidebar-muted/65">
                  {group.label}
                </p>
                <div className="space-y-1">
                  {items.map((item) => (
                    <NavLink
                      key={item.to}
                      to={item.to}
                      end={item.end}
                      onClick={onClose}
                      className={({ isActive }) =>
                        cn(
                          'relative flex items-center gap-3 rounded-xl border border-transparent px-3 py-2.5 text-sm font-medium transition-all duration-200 ease-spring focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ring)]',
                          isActive
                            ? 'border-[#8B5CF6]/40 bg-[#8B5CF6]/15 font-semibold text-white shadow-[0_0_22px_-10px_rgba(139,92,246,0.8)] after:absolute after:right-3 after:top-1/2 after:h-1.5 after:w-1.5 after:-translate-y-1/2 after:rounded-full after:bg-[#A78BFA] after:shadow-[0_0_10px_2px_rgba(139,92,246,0.7)] after:content-[\'\']'
                            : 'text-sidebar-muted hover:bg-surface-elevated hover:text-sidebar-text',
                        )
                      }
                    >
                      <item.icon aria-hidden="true" className="h-[1.05rem] w-[1.05rem] shrink-0" />
                      <span className="min-w-0 flex-1 truncate">{item.label}</span>
                    </NavLink>
                  ))}
                </div>
              </div>
            );
          })}
        </nav>
      </div>
    </div>
  );
}
