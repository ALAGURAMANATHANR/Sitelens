import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type FormEvent,
  type ReactNode,
} from 'react';
import { Check, LockKeyhole, ShieldCheck, Sparkles, X } from 'lucide-react';
import { Button } from '../ui/button';
import { Input } from '../ui/input';
import { Label } from '../ui/label';
import { cn } from '../../utils/utils';

const STORAGE_KEY = 'sitelens.authGate.v1';
export const FREE_ANALYSES = 3;

interface GateState {
  used: number;
  unlocked: boolean;
}

interface StoredGateState extends GateState {
  updatedAt?: string;
}

export interface AuthGatekeeperContextValue {
  used: number;
  limit: number;
  remaining: number;
  unlocked: boolean;
  locked: boolean;
  /** Runs an interactive action when a free use remains, otherwise opens sign-up. */
  gate: (action: () => void | Promise<void>) => Promise<boolean>;
  openSignUp: () => void;
  closeSignUp: () => void;
  /** Local preview only: unlocks unlimited use in this browser. */
  unlock: () => void;
}

const AuthGatekeeperContext = createContext<AuthGatekeeperContextValue | null>(null);

function initialState(): GateState {
  if (typeof window === 'undefined') return { used: 0, unlocked: false };
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) return { used: 0, unlocked: false };
    const parsed = JSON.parse(raw) as Partial<StoredGateState>;
    const used = Number.isFinite(parsed.used) ? Math.max(0, Math.floor(Number(parsed.used))) : 0;
    return { used: Math.min(used, FREE_ANALYSES), unlocked: parsed.unlocked === true };
  } catch {
    return { used: 0, unlocked: false };
  }
}

export function useAuthGatekeeper(): AuthGatekeeperContextValue {
  const context = useContext(AuthGatekeeperContext);
  if (!context) throw new Error('useAuthGatekeeper must be used within AuthGatekeeperProvider');
  return context;
}

export function AuthGatekeeperProvider({ children }: { children: ReactNode }): JSX.Element {
  const [state, setState] = useState<GateState>(initialState);
  const [modalOpen, setModalOpen] = useState(false);
  const stateRef = useRef(state);
  stateRef.current = state;

  useEffect(() => {
    try {
      const payload: StoredGateState = { ...state, updatedAt: new Date().toISOString() };
      window.localStorage.setItem(STORAGE_KEY, JSON.stringify(payload));
    } catch {
      // Storage can be unavailable in private modes; the in-memory gate still works.
    }
  }, [state]);

  const openSignUp = useCallback(() => setModalOpen(true), []);
  const closeSignUp = useCallback(() => setModalOpen(false), []);
  const unlock = useCallback(() => {
    setState({ used: 0, unlocked: true });
    setModalOpen(false);
  }, []);

  const gate = useCallback(async (action: () => void | Promise<void>): Promise<boolean> => {
    const current = stateRef.current;
    if (current.unlocked) {
      await action();
      return true;
    }
    if (current.used >= FREE_ANALYSES) {
      setModalOpen(true);
      return false;
    }

    const next: GateState = { used: current.used + 1, unlocked: false };
    stateRef.current = next;
    setState(next);
    try {
      await action();
    } finally {
      if (next.used >= FREE_ANALYSES) {
        setModalOpen(true);
      }
    }
    return true;
  }, []);

  const value = useMemo<AuthGatekeeperContextValue>(() => {
    const remaining = Math.max(FREE_ANALYSES - state.used, 0);
    return {
      used: state.used,
      limit: FREE_ANALYSES,
      remaining,
      unlocked: state.unlocked,
      locked: !state.unlocked && remaining === 0,
      gate,
      openSignUp,
      closeSignUp,
      unlock,
    };
  }, [closeSignUp, gate, openSignUp, state, unlock]);

  return (
    <AuthGatekeeperContext.Provider value={value}>
      {children}
      <SignUpModal
        open={modalOpen}
        used={state.used}
        unlocked={state.unlocked}
        onClose={closeSignUp}
        onUnlock={unlock}
      />
    </AuthGatekeeperContext.Provider>
  );
}

interface SignUpModalProps {
  open: boolean;
  used: number;
  unlocked: boolean;
  onClose: () => void;
  onUnlock: () => void;
}

function SignUpModal({ open, used, unlocked, onClose, onUnlock }: SignUpModalProps): JSX.Element | null {
  const [email, setEmail] = useState('');
  const [error, setError] = useState<string | null>(null);
  const inputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (!open) return;
    const previous = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    const timer = window.setTimeout(() => inputRef.current?.focus(), 40);
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => {
      document.body.style.overflow = previous;
      window.clearTimeout(timer);
      window.removeEventListener('keydown', onKeyDown);
    };
  }, [onClose, open]);

  useEffect(() => {
    if (open) {
      setError(null);
      setEmail('');
    }
  }, [open]);

  if (!open) return null;

  const exhausted = used >= FREE_ANALYSES && !unlocked;
  const onSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const trimmed = email.trim();
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmed)) {
      setError('Enter a valid work email to continue.');
      return;
    }
    onUnlock();
  };

  return (
    <div
      className="fixed inset-0 z-[100] flex items-center justify-center overflow-y-auto bg-black/80 p-4 backdrop-blur-xl"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget) onClose();
      }}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="signup-title"
        aria-describedby="signup-description"
        className="relative w-full max-w-lg overflow-hidden rounded-2xl border border-sidebar-border bg-sidebar-card/95 text-sidebar-text shadow-glow backdrop-blur-2xl"
      >
        <div className="h-1.5 w-full bg-primary" aria-hidden="true" />
        <div className="pointer-events-none absolute -right-20 -top-24 h-64 w-64 rounded-full bg-primary/25 blur-3xl" />
        <div className="pointer-events-none absolute -bottom-24 -left-20 h-56 w-56 rounded-full bg-brand-indigo/15 blur-3xl" />

        <button
          type="button"
          onClick={onClose}
          aria-label="Close sign-up dialog"
          className="absolute right-4 top-5 z-10 rounded-xl p-2 text-sidebar-muted transition-all hover:bg-primary/10 hover:text-sidebar-text focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
        >
          <X className="h-4 w-4" />
        </button>

        <div className="relative p-6 sm:p-8">
          <div className="flex h-12 w-12 items-center justify-center rounded-2xl border border-primary/30 bg-primary/15 text-primary">
            <LockKeyhole className="h-6 w-6" aria-hidden="true" />
          </div>

          <div className="mt-5 flex flex-wrap items-center gap-2">
            <span className="inline-flex items-center gap-1 rounded-full bg-primary/15 px-2.5 py-1 text-[0.68rem] font-semibold uppercase tracking-[0.16em] text-primary">
              <Sparkles className="h-3 w-3" aria-hidden="true" />
              {unlocked ? 'Preview unlocked' : exhausted ? 'Free analyses complete' : 'Unlock unlimited analyses'}
            </span>
            <span className="text-xs text-sidebar-muted">
              {unlocked ? 'Unlimited use in this browser' : `${used}/${FREE_ANALYSES} used in this browser`}
            </span>
          </div>

          <h2 id="signup-title" className="mt-4 text-2xl font-semibold tracking-tight text-sidebar-text">
            Keep the momentum going
          </h2>
          <p id="signup-description" className="mt-2 text-sm leading-6 text-sidebar-muted">
            {unlocked
              ? 'Unlimited preview access is active in this browser. This local build has no account service; no email or usage data leaves your device.'
              : exhausted
                ? `You have used all ${FREE_ANALYSES} free analyses. Create a SiteLens account to keep running audits, AI-visibility checks, competitor benchmarks and rank checks without interruption.`
                : `You have ${Math.max(FREE_ANALYSES - used, 0)} of ${FREE_ANALYSES} free analyses left. Create a SiteLens account now to keep the workspace available without interruption.`}
          </p>

          <div className="mt-5 grid gap-2 rounded-xl border border-sidebar-border bg-background/70 p-3 text-xs text-sidebar-muted sm:grid-cols-3">
            {['Unlimited analyses', 'Saved evidence history', 'Agent-ready exports'].map((item) => (
              <span key={item} className="flex items-center gap-1.5">
                <Check className="h-3.5 w-3.5 shrink-0 text-success" aria-hidden="true" />
                {item}
              </span>
            ))}
          </div>

          <form className="mt-6 space-y-4" onSubmit={onSubmit} noValidate>
            <div className="space-y-1.5">
              <Label htmlFor="gate-email" className="text-sidebar-text">
                Work email
              </Label>
              <Input
                id="gate-email"
                ref={inputRef}
                type="email"
                autoComplete="email"
                placeholder="you@company.com"
                value={email}
                onChange={(event) => {
                  setEmail(event.target.value);
                  if (error) setError(null);
                }}
                aria-invalid={error ? true : undefined}
                aria-describedby={error ? 'gate-email-error' : undefined}
                className="border-sidebar-border bg-background/70 text-sidebar-text placeholder:text-sidebar-muted/60 focus-visible:border-primary"
              />
              {error && (
                <p id="gate-email-error" className="text-xs font-medium text-danger">
                  {error}
                </p>
              )}
            </div>

            <Button type="submit" variant="brand" size="lg" className="w-full">
              <ShieldCheck className="h-4 w-4" aria-hidden="true" />
              {unlocked ? 'Continue' : 'Create free account'}
            </Button>
          </form>

          <p className="mt-4 text-center text-[0.68rem] leading-5 text-sidebar-muted/70">
            Local preview: this build has no account service. Submitting unlocks unlimited use in this
            browser only and stores no email address.
          </p>
        </div>
      </div>
    </div>
  );
}

/** Small inline usage meter used beside gated forms. */
export function AuthGatekeeperMeter({ className }: { className?: string }): JSX.Element {
  const { used, limit, remaining, unlocked, openSignUp } = useAuthGatekeeper();
  return (
    <button
      type="button"
      onClick={openSignUp}
      className={cn(
        'inline-flex items-center gap-2 rounded-full border border-primary/25 bg-primary/10 px-3 py-1 text-xs text-foreground shadow-[0_0_24px_-14px_var(--primary)] transition-all duration-200 ease-spring hover:border-primary/50 hover:bg-primary/15',
        className,
      )}
    >
      <ShieldCheck className="h-3.5 w-3.5 text-primary" aria-hidden="true" />
      {unlocked ? 'Unlimited preview unlocked' : `${remaining} of ${limit} free analyses left`}
      <span className="sr-only">. Used {used}. Open sign-up.</span>
    </button>
  );
}
