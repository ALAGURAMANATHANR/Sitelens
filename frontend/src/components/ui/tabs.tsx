import { useRef, useState, type KeyboardEvent, type ReactNode } from 'react';
import { cn } from '../../utils/utils';

export interface TabItem {
  id: string;
  label: ReactNode;
  /** Optional count badge shown after the label. */
  count?: number;
  disabled?: boolean;
}

interface TabsProps {
  items: TabItem[];
  value: string;
  onChange: (id: string) => void;
  className?: string;
  label: string;
}

/** Simple accessible tablist: click, Tab + Enter/Space, and arrow-key navigation. */
export function Tabs({ items, value, onChange, className, label }: TabsProps): JSX.Element {
  const listRef = useRef<HTMLDivElement>(null);

  const focusTab = (index: number) => {
    const buttons = listRef.current?.querySelectorAll<HTMLButtonElement>('[role="tab"]:not([disabled])');
    if (!buttons || buttons.length === 0) return;
    const bounded = ((index % buttons.length) + buttons.length) % buttons.length;
    buttons[bounded]?.focus();
  };

  const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    const enabled = items.filter((item) => !item.disabled);
    const current = enabled.findIndex((item) => item.id === value);
    if (event.key === 'ArrowRight' || event.key === 'ArrowDown') {
      event.preventDefault();
      focusTab(current + 1);
      const next = enabled[(current + 1) % enabled.length];
      if (next) onChange(next.id);
    } else if (event.key === 'ArrowLeft' || event.key === 'ArrowUp') {
      event.preventDefault();
      focusTab(current - 1);
      const prev = enabled[(current - 1 + enabled.length) % enabled.length];
      if (prev) onChange(prev.id);
    } else if (event.key === 'Home') {
      event.preventDefault();
      const first = enabled[0];
      if (first) {
        focusTab(0);
        onChange(first.id);
      }
    } else if (event.key === 'End') {
      event.preventDefault();
      const last = enabled[enabled.length - 1];
      if (last) {
        focusTab(enabled.length - 1);
        onChange(last.id);
      }
    }
  };

  return (
    <div role="tablist" aria-label={label} ref={listRef} onKeyDown={onKeyDown} className={cn('flex flex-wrap gap-1 rounded-xl border border-border/70 bg-surface/40 p-1', className)}>
      {items.map((item) => {
        const selected = item.id === value;
        return (
          <button
            key={item.id}
            type="button"
            role="tab"
            aria-selected={selected}
            tabIndex={selected ? 0 : -1}
            disabled={item.disabled}
            onClick={() => onChange(item.id)}
            className={cn(
              'inline-flex h-8 items-center gap-1.5 rounded-lg px-3 text-sm font-medium transition-all duration-200 ease-spring focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ring)] disabled:opacity-50',
              selected
                ? 'bg-primary/15 text-foreground shadow-[inset_0_0_0_1px_rgb(255_255_255_/_0.16)]'
                : 'text-muted hover:bg-surface/80 hover:text-foreground',
            )}
          >
            {item.label}
            {typeof item.count === 'number' && (
              <span className="tabular-nums text-xs text-muted">{item.count}</span>
            )}
          </button>
        );
      })}
    </div>
  );
}
