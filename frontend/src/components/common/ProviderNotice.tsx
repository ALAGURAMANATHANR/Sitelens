import type { ReactNode } from 'react';
import { Alert } from '../ui/alert';
import type { ApiError } from '../../services/api/errors';

export interface ProviderNoticeProps {
  /** Provider display name, e.g. "DataForSEO". */
  providerName?: string;
  /** Reason from `GET /api/providers` (`provider.reason`). */
  reason?: string | null;
  /** Env vars from a `503 PROVIDER_NOT_CONFIGURED` error's `details.missingProperties`. */
  missingProperties?: string[];
  children?: ReactNode;
  className?: string;
}

/** Extracts `details.missingProperties` from a contract error, when present. */
export function missingPropertiesFromError(error: ApiError | null): string[] {
  if (!error) return [];
  const details = error.details;
  if (typeof details !== 'object' || details === null) return [];
  const value = (details as Record<string, unknown>).missingProperties;
  if (!Array.isArray(value)) return [];
  return value.filter((entry): entry is string => typeof entry === 'string');
}

/**
 * Configuration panel shown instead of fake metrics when a provider is missing
 * credentials on the backend.
 */
export function ProviderNotice({
  providerName = 'Provider',
  reason,
  missingProperties = [],
  children,
  className,
}: ProviderNoticeProps): JSX.Element {
  return (
    <Alert variant="warning" title={`${providerName} is not configured`} className={className}>
      <p>
        {reason ??
          'This provider has no credentials on the backend, so no real data can be retrieved.'}
      </p>
      {missingProperties.length > 0 && (
        <>
          <p className="mt-2">Set the following environment variables on the backend and restart it:</p>
          <ul className="mt-1 space-y-0.5 font-mono text-xs text-foreground">
            {missingProperties.map((property) => (
              <li key={property}>{property}</li>
            ))}
          </ul>
        </>
      )}
      {children}
      <p className="mt-2">
        This platform never fabricates metrics — values stay empty until the provider is configured.
      </p>
    </Alert>
  );
}
