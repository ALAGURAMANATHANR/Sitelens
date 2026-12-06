import type { ProvidersResponse, ProviderStatus } from '../types/api';

export type DataProviderKey = 'openai' | 'dataforseo' | 'serpapi';

export interface ActiveDataProvider {
  key: DataProviderKey;
  status: ProviderStatus;
  /** True when at least one provider for this operation is usable. */
  configured: boolean;
  /** True when the active provider returns estimates. */
  estimates: boolean;
}

function statusFor(providers: ProvidersResponse, key: DataProviderKey): ProviderStatus {
  if (key === 'serpapi') return providers.serpApi;
  if (key === 'openai') return providers.openai;
  return providers.dataForSeo;
}

/**
 * Organic-rank provider, mirroring the backend precedence:
 * SerpApi when configured, otherwise DataForSEO. OpenAI is never selected for ranks.
 */
export function activeDataProvider(providers: ProvidersResponse | null): ActiveDataProvider | null {
  if (!providers) return null;
  const key: DataProviderKey =
    providers.activeProvider ??
    (providers.serpApi.configured
      ? 'serpapi'
      : providers.dataForSeo.configured
        ? 'dataforseo'
        : 'serpapi');
  const status = statusFor(providers, key);
  return {
    key,
    status,
    configured: providers.serpApi.configured || providers.dataForSeo.configured,
    estimates: status.estimates,
  };
}

/**
 * Domain-metric provider, mirroring the backend precedence: OpenAI when configured,
 * otherwise DataForSEO. SerpApi has no backlink index and is never selected here.
 */
export function activeDomainProvider(providers: ProvidersResponse | null): ActiveDataProvider | null {
  if (!providers) return null;
  const key: DataProviderKey =
    providers.activeDomainProvider ??
    (providers.openai.configured
      ? 'openai'
      : providers.dataForSeo.configured
        ? 'dataforseo'
        : 'openai');
  const status = statusFor(providers, key);
  return {
    key,
    status,
    configured: providers.openai.configured || providers.dataForSeo.configured,
    estimates: status.estimates,
  };
}

/** Environment variables a provider needs, used by the not-configured notices. */
export function missingProviderProperties(provider: ActiveDataProvider | null): string[] {
  if (!provider) return [];
  if (provider.key === 'serpapi') return ['SERP_API_KEY'];
  if (provider.key === 'openai') return ['OPENAI_API_KEY'];
  return ['DATAFORSEO_LOGIN', 'DATAFORSEO_PASSWORD'];
}


