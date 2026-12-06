import type { ReactNode } from 'react';
import { AuthGatekeeperProvider } from '../../components/gate/AuthGatekeeper';
import { ThemeProvider } from './ThemeProvider';

/** App-wide providers: theme, then the interactive-use gate. */
export function AppProviders({ children }: { children: ReactNode }): JSX.Element {
  return (
    <ThemeProvider>
      <AuthGatekeeperProvider>{children}</AuthGatekeeperProvider>
    </ThemeProvider>
  );
}
