import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useId,
  useRef,
  useState,
  type ButtonHTMLAttributes,
  type KeyboardEvent,
  type ReactNode,
  type Ref,
} from 'react';
import { cn } from '../../utils/utils';

interface MenuContextValue {
  close: (refocus?: boolean) => void;
}

const MenuContext = createContext<MenuContextValue | null>(null);

export interface DropdownTriggerProps {
  ref: Ref<HTMLButtonElement>;
  id: string;
  type: 'button';
  onClick: () => void;
  'aria-haspopup': 'menu';
  'aria-expanded': boolean;
  'aria-controls': string;
}

export interface DropdownMenuProps {
  /** Accessible name of the menu. */
  label: string;
  /** Render the trigger; spread the provided props onto your own `<button>`. */
  trigger: (props: DropdownTriggerProps) => ReactNode;
  children: ReactNode;
  align?: 'start' | 'end';
  menuClassName?: string;
  className?: string;
}

/**
 * Accessible dropdown menu: `aria-haspopup`/`aria-expanded` on the trigger,
 * `role="menu"` + arrow-key navigation, Escape and outside-click to close.
 */
export function DropdownMenu({
  label,
  trigger,
  children,
  align = 'end',
  menuClassName,
  className,
}: DropdownMenuProps): JSX.Element {
  const [open, setOpen] = useState(false);
  const menuId = useId();
  const triggerId = `${menuId}-trigger`;
  const containerRef = useRef<HTMLDivElement | null>(null);
  const menuRef = useRef<HTMLDivElement | null>(null);
  const triggerRef = useRef<HTMLButtonElement | null>(null);

  const close = useCallback((refocus = true) => {
    setOpen(false);
    if (refocus) triggerRef.current?.focus();
  }, []);

  useEffect(() => {
    if (!open) return;
    const onPointerDown = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', onPointerDown);
    return () => document.removeEventListener('mousedown', onPointerDown);
  }, [open]);

  useEffect(() => {
    if (!open) return;
    const first = menuRef.current?.querySelector<HTMLElement>('[role^="menuitem"]');
    first?.focus();
  }, [open]);

  const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    if (event.key === 'Escape') {
      event.preventDefault();
      close();
      return;
    }
    if (event.key === 'Tab') {
      setOpen(false);
      return;
    }
    if (event.key !== 'ArrowDown' && event.key !== 'ArrowUp') return;
    event.preventDefault();
    const items = Array.from(
      menuRef.current?.querySelectorAll<HTMLElement>('[role^="menuitem"]:not([aria-disabled="true"])') ?? [],
    );
    if (items.length === 0) return;
    const current = items.indexOf(document.activeElement as HTMLElement);
    const next =
      event.key === 'ArrowDown' ? (current + 1) % items.length : (current - 1 + items.length) % items.length;
    items[next]?.focus();
  };

  return (
    <div ref={containerRef} className={cn('relative', className)}>
      {trigger({
        ref: triggerRef,
        id: triggerId,
        type: 'button',
        onClick: () => setOpen((value) => !value),
        'aria-haspopup': 'menu',
        'aria-expanded': open,
        'aria-controls': open ? menuId : '',
      })}
      {open && (
        <div
          ref={menuRef}
          id={menuId}
          role="menu"
          aria-label={label}
          aria-labelledby={triggerId}
          onKeyDown={onKeyDown}
          className={cn(
            'absolute z-50 mt-1 min-w-[11rem] overflow-hidden rounded-xl border border-border/80 bg-card/95 p-1.5 shadow-glow backdrop-blur-xl focus:outline-none',
            align === 'end' ? 'right-0' : 'left-0',
            menuClassName,
          )}
        >
          <MenuContext.Provider value={{ close }}>
            {children}
          </MenuContext.Provider>
        </div>
      )}
    </div>
  );
}

export interface DropdownMenuItemProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  role?: 'menuitem' | 'menuitemradio' | 'menuitemcheckbox';
  checked?: boolean;
  closeOnSelect?: boolean;
}

export function DropdownMenuItem({
  className,
  role = 'menuitem',
  checked,
  closeOnSelect = true,
  onClick,
  children,
  ...props
}: DropdownMenuItemProps): JSX.Element {
  const context = useContext(MenuContext);
  const isCheckable = role === 'menuitemradio' || role === 'menuitemcheckbox';
  return (
    <button
      type="button"
      role={role}
      aria-checked={isCheckable ? Boolean(checked) : undefined}
      tabIndex={-1}
      onClick={(event) => {
        onClick?.(event);
        if (closeOnSelect) context?.close(true);
      }}
      className={cn(
        'flex w-full items-center gap-2 rounded-lg px-2.5 py-2 text-left text-sm text-foreground transition-colors hover:bg-primary/10 focus:bg-primary/10 focus:outline-none',
        className,
      )}
      {...props}
    >
      {children}
    </button>
  );
}
