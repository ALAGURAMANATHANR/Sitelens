import { Compass } from 'lucide-react';
import { Link } from 'react-router-dom';
import { buttonVariants } from '../components/ui/button';
import { EmptyState } from '../components/ui/empty-state';
import { PageHeader } from '../components/layout/PageHeader';

export function NotFoundPage(): JSX.Element {
  return (
    <div className="space-y-6">
      <PageHeader title="Page not found" description="The page you were looking for does not exist." />
      <EmptyState
        icon={Compass}
        title="404 — nothing here"
        description="Check the address, or jump back to the dashboard to pick up where you left off."
        action={
          <Link to="/dashboard" className={buttonVariants({ variant: 'default' })}>
            Back to dashboard
          </Link>
        }
      />
    </div>
  );
}
