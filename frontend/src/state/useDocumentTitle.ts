import { useEffect } from 'react';

const BASE_TITLE = 'SiteLens';

/** Sets `document.title` for the lifetime of the calling page. */
export function useDocumentTitle(title: string | null): void {
  useEffect(() => {
    document.title = title ? `${title} · ${BASE_TITLE}` : `${BASE_TITLE} — Analyze. Optimize. Rank.`;
    return () => {
      document.title = `${BASE_TITLE} — Analyze. Optimize. Rank.`;
    };
  }, [title]);
}
