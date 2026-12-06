import type { ReactNode } from 'react';
import { AuthProvider } from '../../state/auth/AuthProvider';
import { ThemeProvider } from './ThemeProvider';

/** App-wide providers: theme, then real JWT session auth. */
export function AppProviders({ children }: { children: ReactNode }): JSX.Element {
  return (
    <ThemeProvider>
      <AuthProvider>{children}</AuthProvider>
    </ThemeProvider>
  );
}
