import { useState, type FormEvent } from 'react';
import { ArrowRight, Globe2 } from 'lucide-react';
import { useNavigate } from 'react-router-dom';
import { Button } from '../../components/ui/button';
import { Input } from '../../components/ui/input';
import { validateAuditUrl } from '../../utils/validation';

/** Optional URL field on 404 — jump straight into a new audit. */
export function NotFoundAuditForm(): JSX.Element {
  const navigate = useNavigate();
  const [url, setUrl] = useState('');
  const [error, setError] = useState<string | null>(null);

  const onSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const candidate = url.trim();
    const absolute = /^[a-z][a-z0-9+.-]*:\/\//i.test(candidate) ? candidate : `https://${candidate}`;
    const validation = validateAuditUrl(absolute);
    setError(validation);
    if (validation) return;
    navigate(`/audits/new?url=${encodeURIComponent(absolute)}&run=1`);
  };

  return (
    <form onSubmit={onSubmit} className="space-y-2" noValidate>
      <label htmlFor="not-found-url" className="text-xs font-semibold text-muted">
        Or audit a site URL
      </label>
      <div className="flex flex-col gap-2 sm:flex-row">
        <div className="relative flex-1">
          <Globe2
            aria-hidden="true"
            className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted"
          />
          <Input
            id="not-found-url"
            type="text"
            inputMode="url"
            autoComplete="url"
            value={url}
            onChange={(event) => {
              setUrl(event.target.value);
              if (error) setError(null);
            }}
            placeholder="example.com"
            aria-invalid={Boolean(error)}
            aria-describedby={error ? 'not-found-url-error' : undefined}
            className="h-11 pl-10"
          />
        </div>
        <Button type="submit" variant="brand" size="lg" className="h-11 shrink-0">
          Run audit
          <ArrowRight aria-hidden="true" className="h-4 w-4" />
        </Button>
      </div>
      {error && (
        <p id="not-found-url-error" className="text-xs font-medium text-danger" role="alert">
          {error}
        </p>
      )}
    </form>
  );
}
