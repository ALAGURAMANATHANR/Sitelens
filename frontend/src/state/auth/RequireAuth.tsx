import { Navigate, useLocation } from 'react-router-dom';
import { Spinner } from '../../components/ui/spinner';
import { useAuth } from './AuthProvider';

/** Blocks product routes until a session exists; otherwise send to login. */
export function RequireAuth({ children }: { children: JSX.Element }): JSX.Element {
  const { status } = useAuth();
  const location = useLocation();

  if (status === 'loading') {
    return (
      <div className="flex min-h-[50vh] items-center justify-center gap-3 text-sm text-muted">
        <Spinner className="h-5 w-5" />
        Checking session…
      </div>
    );
  }

  if (status !== 'authenticated') {
    const next = `${location.pathname}${location.search}`;
    return <Navigate to={`/login?next=${encodeURIComponent(next)}`} replace />;
  }

  return children;
}
