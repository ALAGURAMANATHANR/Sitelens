import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import { authApi } from '../../services/auth/authApi';
import {
  clearAccessToken,
  setAccessToken,
  setUnauthorizedHandler,
} from '../../services/auth/sessionToken';
import type { AuthUser } from '../../services/auth/types';

export type AuthStatus = 'loading' | 'authenticated' | 'anonymous';

export interface AuthContextValue {
  user: AuthUser | null;
  status: AuthStatus;
  isAuthenticated: boolean;
  login: (email: string, password: string) => Promise<void>;
  register: (email: string, password: string) => Promise<AuthUser>;
  verifyEmail: (email: string, code: string) => Promise<void>;
  resendVerification: (email: string) => Promise<string>;
  logout: () => Promise<void>;
  /** Apply a TokenResponse from login/refresh. */
  acceptSession: (accessToken: string, user: AuthUser) => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth must be used within AuthProvider');
  return context;
}

export function AuthProvider({ children }: { children: ReactNode }): JSX.Element {
  const [user, setUser] = useState<AuthUser | null>(null);
  const [status, setStatus] = useState<AuthStatus>('loading');

  const acceptSession = useCallback((accessToken: string, nextUser: AuthUser) => {
    setAccessToken(accessToken);
    setUser(nextUser);
    setStatus('authenticated');
  }, []);

  const clearSession = useCallback(() => {
    clearAccessToken();
    setUser(null);
    setStatus('anonymous');
  }, []);

  useEffect(() => {
    setUnauthorizedHandler(() => {
      clearSession();
    });
    return () => setUnauthorizedHandler(null);
  }, [clearSession]);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const session = await authApi.refresh();
        if (cancelled) return;
        acceptSession(session.accessToken, normalizeUser(session.user));
      } catch {
        if (!cancelled) clearSession();
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [acceptSession, clearSession]);

  const login = useCallback(
    async (email: string, password: string) => {
      const session = await authApi.login(email.trim(), password);
      acceptSession(session.accessToken, normalizeUser(session.user));
    },
    [acceptSession],
  );

  const register = useCallback(async (email: string, password: string) => {
    const created = await authApi.register(email.trim(), password);
    return normalizeUser(created);
  }, []);

  const verifyEmail = useCallback(async (email: string, code: string) => {
    await authApi.verifyEmail(email.trim(), code.trim());
  }, []);

  const resendVerification = useCallback(async (email: string) => {
    const response = await authApi.resendVerification(email.trim());
    return response.message;
  }, []);

  const logout = useCallback(async () => {
    try {
      await authApi.logout();
    } finally {
      clearSession();
    }
  }, [clearSession]);

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      status,
      isAuthenticated: status === 'authenticated',
      login,
      register,
      verifyEmail,
      resendVerification,
      logout,
      acceptSession,
    }),
    [acceptSession, login, logout, register, resendVerification, status, user, verifyEmail],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

function normalizeUser(user: AuthUser): AuthUser {
  return {
    id: String(user.id),
    email: user.email,
    createdAt: user.createdAt ?? null,
  };
}
