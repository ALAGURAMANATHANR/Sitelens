import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ThemeProvider, useTheme } from '../app/providers/ThemeProvider';
import { ThemeToggle } from '../components/layout/Topbar';

function mockMatchMedia(prefersDark: boolean) {
  const media = {
    matches: prefersDark,
    media: '(prefers-color-scheme: dark)',
    onchange: null,
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
    addListener: vi.fn(),
    removeListener: vi.fn(),
    dispatchEvent: vi.fn(),
  };
  vi.stubGlobal(
    'matchMedia',
    vi.fn(() => media as unknown as MediaQueryList),
  );
}

function ThemeHarness() {
  const { preference, resolvedTheme, setPreference } = useTheme();
  return (
    <div>
      <span data-testid="preference">{preference}</span>
      <span data-testid="resolved">{resolvedTheme}</span>
      <button type="button" onClick={() => setPreference('dark')}>
        dark
      </button>
      <button type="button" onClick={() => setPreference('light')}>
        light
      </button>
      <button type="button" onClick={() => setPreference('system')}>
        system
      </button>
    </div>
  );
}

beforeEach(() => {
  localStorage.clear();
  document.documentElement.className = '';
  mockMatchMedia(false);
});

afterEach(() => {
  vi.unstubAllGlobals();
  localStorage.clear();
});

describe('ThemeProvider', () => {
  it('defaults to the Jasper dark theme when no preference is stored', () => {
    mockMatchMedia(false);

    render(
      <ThemeProvider>
        <ThemeHarness />
      </ThemeProvider>,
    );

    expect(screen.getByTestId('preference')).toHaveTextContent('dark');
    expect(screen.getByTestId('resolved')).toHaveTextContent('dark');
    expect(document.documentElement).toHaveClass('dark');
    expect(document.documentElement.style.colorScheme).toBe('dark');
  });

  it('follows the system preference when System is selected', () => {
    localStorage.setItem('sitelens.theme', 'system');
    mockMatchMedia(true);

    render(
      <ThemeProvider>
        <ThemeHarness />
      </ThemeProvider>,
    );

    expect(screen.getByTestId('preference')).toHaveTextContent('system');
    expect(screen.getByTestId('resolved')).toHaveTextContent('dark');
    expect(document.documentElement).toHaveClass('dark');
  });

  it('uses the persisted preference on a fresh mount', () => {
    localStorage.setItem('sitelens.theme', 'dark');

    render(
      <ThemeProvider>
        <ThemeHarness />
      </ThemeProvider>,
    );

    expect(screen.getByTestId('preference')).toHaveTextContent('dark');
    expect(document.documentElement).toHaveClass('dark');
  });

  it('adds the dark class and persists the choice when switching to Dark', async () => {
    const user = userEvent.setup();
    localStorage.setItem('sitelens.theme', 'light');
    render(
      <ThemeProvider>
        <ThemeHarness />
      </ThemeProvider>,
    );

    expect(document.documentElement).not.toHaveClass('dark');

    await user.click(screen.getByRole('button', { name: 'dark' }));

    expect(document.documentElement).toHaveClass('dark');
    expect(localStorage.getItem('sitelens.theme')).toBe('dark');
    expect(document.documentElement.style.colorScheme).toBe('dark');
  });

  it('keeps the dark theme after a remount that reads localStorage', async () => {
    const user = userEvent.setup();
    const first = render(
      <ThemeProvider>
        <ThemeHarness />
      </ThemeProvider>,
    );

    await user.click(screen.getByRole('button', { name: 'dark' }));
    first.unmount();

    render(
      <ThemeProvider>
        <ThemeHarness />
      </ThemeProvider>,
    );

    expect(document.documentElement).toHaveClass('dark');
    expect(screen.getByTestId('preference')).toHaveTextContent('dark');
  });

  it('switches themes without reloading the page', async () => {
    const user = userEvent.setup();
    const reload = vi.fn();
    const originalLocation = window.location;
    let redefined = false;
    try {
      Object.defineProperty(window, 'location', {
        configurable: true,
        writable: true,
        value: { ...originalLocation, reload },
      });
      redefined = true;
    } catch {
      redefined = false;
    }

    render(
      <ThemeProvider>
        <ThemeHarness />
      </ThemeProvider>,
    );

    await user.click(screen.getByRole('button', { name: 'dark' }));
    await user.click(screen.getByRole('button', { name: 'light' }));

    expect(document.documentElement).not.toHaveClass('dark');
    expect(redefined ? reload : undefined).not.toHaveBeenCalled();

    Object.defineProperty(window, 'location', {
      configurable: true,
      writable: true,
      value: originalLocation,
    });
  });
});

describe('ThemeToggle', () => {
  it('exposes an accessible menu and applies the selected theme', async () => {
    const user = userEvent.setup();
    render(
      <ThemeProvider>
        <ThemeToggle />
      </ThemeProvider>,
    );

    const trigger = screen.getByRole('button', { name: /theme:/i });
    expect(trigger).toHaveAttribute('aria-haspopup', 'menu');
    expect(trigger).toHaveAttribute('aria-expanded', 'false');

    await user.click(trigger);
    expect(trigger).toHaveAttribute('aria-expanded', 'true');

    const darkOption = screen.getByRole('menuitemradio', { name: /dark/i });
    expect(darkOption).toHaveAttribute('aria-checked', 'true');

    const lightOption = screen.getByRole('menuitemradio', { name: /light/i });
    expect(lightOption).toHaveAttribute('aria-checked', 'false');
    await user.click(lightOption);

    expect(document.documentElement).not.toHaveClass('dark');
    expect(localStorage.getItem('sitelens.theme')).toBe('light');
    expect(screen.queryByRole('menu')).not.toBeInTheDocument();
  });

  it('closes on Escape', async () => {
    const user = userEvent.setup();
    render(
      <ThemeProvider>
        <ThemeToggle />
      </ThemeProvider>,
    );

    await user.click(screen.getByRole('button', { name: /theme:/i }));
    expect(screen.getByRole('menu')).toBeInTheDocument();

    await user.keyboard('{Escape}');
    expect(screen.queryByRole('menu')).not.toBeInTheDocument();
  });
});
