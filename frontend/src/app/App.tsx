import { BrowserRouter, useLocation } from 'react-router-dom';
import { AppShell } from '../components/layout/AppShell';
import { LandingPage } from '../pages/LandingPage';
import { AppRoutes } from './routes';

function AppContent(): JSX.Element {
  const location = useLocation();
  if (location.pathname === '/') {
    return <LandingPage />;
  }
  return (
    <AppShell>
      <AppRoutes />
    </AppShell>
  );
}

export function App(): JSX.Element {
  return (
    <BrowserRouter>
      <AppContent />
    </BrowserRouter>
  );
}
