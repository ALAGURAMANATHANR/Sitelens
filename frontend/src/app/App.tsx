import { BrowserRouter, useLocation } from 'react-router-dom';
import { AppShell } from '../components/layout/AppShell';
import { LandingPage } from '../pages/LandingPage';
import { LoginPage } from '../pages/auth/LoginPage';
import { RegisterPage } from '../pages/auth/RegisterPage';
import { VerifyEmailPage } from '../pages/auth/VerifyEmailPage';
import { RequireAuth } from '../state/auth/RequireAuth';
import { AppRoutes } from './routes';

function AppContent(): JSX.Element {
  const location = useLocation();
  const path = location.pathname;

  if (path === '/') {
    return <LandingPage />;
  }
  if (path === '/login') {
    return <LoginPage />;
  }
  if (path === '/register') {
    return <RegisterPage />;
  }
  if (path === '/verify-email') {
    return <VerifyEmailPage />;
  }

  return (
    <RequireAuth>
      <AppShell>
        <AppRoutes />
      </AppShell>
    </RequireAuth>
  );
}

export function App(): JSX.Element {
  return (
    <BrowserRouter>
      <AppContent />
    </BrowserRouter>
  );
}
