import type { Device } from '../types/api';

export interface LocationOption {
  code: string;
  name: string;
  country: string;
}

/** DataForSEO location codes for the supported markets. */
export const LOCATION_OPTIONS: LocationOption[] = [
  { code: '2840', name: 'United States', country: 'US' },
  { code: '2826', name: 'United Kingdom', country: 'GB' },
  { code: '2124', name: 'Canada', country: 'CA' },
  { code: '2036', name: 'Australia', country: 'AU' },
  { code: '2356', name: 'India', country: 'IN' },
  { code: '2276', name: 'Germany', country: 'DE' },
  { code: '2250', name: 'France', country: 'FR' },
  { code: '2724', name: 'Spain', country: 'ES' },
  { code: '2380', name: 'Italy', country: 'IT' },
  { code: '2076', name: 'Brazil', country: 'BR' },
  { code: '2528', name: 'Netherlands', country: 'NL' },
  { code: '2392', name: 'Japan', country: 'JP' },
];

export const LANGUAGE_OPTIONS: Array<{ code: string; name: string }> = [
  { code: 'en', name: 'English' },
  { code: 'es', name: 'Spanish' },
  { code: 'fr', name: 'French' },
  { code: 'de', name: 'German' },
  { code: 'it', name: 'Italian' },
  { code: 'pt', name: 'Portuguese' },
  { code: 'ja', name: 'Japanese' },
  { code: 'nl', name: 'Dutch' },
  { code: 'hi', name: 'Hindi' },
];

/** Resolves a canonical provider code or a two-letter country alias. */
export function locationCodeFor(value: string | null): string {
  const fallback = LOCATION_OPTIONS[0]?.code ?? '2840';
  if (!value) return fallback;
  const normalized = value.trim().toLowerCase();
  const match = LOCATION_OPTIONS.find(
    (option) => option.code === normalized || option.country.toLowerCase() === normalized,
  );
  return match?.code ?? fallback;
}

export function deviceFor(value: string | null): Device {
  return value?.trim().toLowerCase() === 'mobile' ? 'Mobile' : 'Desktop';
}
