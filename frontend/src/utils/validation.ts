/** Client-side validation mirroring the backend's input rules. */

/** Validates a page URL for `POST /api/audits` (absolute http/https URL with a real host). */
export function validateAuditUrl(value: string): string | null {
  const trimmed = value.trim();
  if (trimmed.length === 0) return 'Enter a URL to audit.';

  let url: URL;
  try {
    url = new URL(trimmed);
  } catch {
    return 'Enter a valid absolute URL, e.g. https://example.com/page.';
  }

  if (url.protocol !== 'http:' && url.protocol !== 'https:') {
    return 'Only http:// and https:// URLs can be audited.';
  }
  if (url.hostname.length === 0 || (!url.hostname.includes('.') && url.hostname !== 'localhost')) {
    return 'Enter a valid host name, e.g. example.com.';
  }
  return null;
}

/** Strips scheme, path and leading `www.` so users can paste any domain form. */
export function normalizeDomain(value: string): string {
  return value
    .trim()
    .toLowerCase()
    .replace(/^https?:\/\//, '')
    .replace(/^www\./, '')
    .replace(/[/?#].*$/, '');
}

export function validateDomain(value: string): string | null {
  const domain = normalizeDomain(value);
  if (domain.length === 0) return 'Enter a domain, e.g. example.com.';
  if (/\s/.test(domain)) return 'Domains cannot contain spaces.';
  if (!/^[a-z0-9-]+(\.[a-z0-9-]+)+$/.test(domain)) return 'Enter a valid domain name, e.g. example.com.';
  return null;
}

export function validateKeyword(value: string): string | null {
  const keyword = value.trim();
  if (keyword.length === 0) return 'Enter the keyword you want to track.';
  if (keyword.length > 200) return 'Keywords must be 200 characters or fewer.';
  return null;
}
