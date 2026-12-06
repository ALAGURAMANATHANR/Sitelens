import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { AuditScopeNote } from '../pages/audits/components/AuditScopeNote';
import type { AnalysisScope } from '../types/api';

const LIMITATION =
  'Analysis is based on the raw HTML fetched over HTTP. Client-side JavaScript was not executed, so checks of the rendered DOM (e.g. dynamically injected headings or attributes) are not included.';

const staticScope: AnalysisScope = {
  staticHtml: true,
  browserRendering: false,
  pageSpeedInsights: false,
  limitations: [LIMITATION],
};

describe('AuditScopeNote', () => {
  it('renders the limitation text from the contract', () => {
    render(<AuditScopeNote scope={staticScope} />);

    expect(screen.getByText(LIMITATION)).toBeInTheDocument();
    expect(screen.getByText(/static html fetched over http/i)).toBeInTheDocument();
  });

  it('flags browser rendering as not performed when it was not used', () => {
    render(<AuditScopeNote scope={staticScope} />);

    const row = screen.getByText('Browser rendering').closest('li');
    expect(row).not.toBeNull();
    expect(row).toHaveTextContent('Not performed');

    const pageSpeedRow = screen.getByText('PageSpeed Insights').closest('li');
    expect(pageSpeedRow).toHaveTextContent('Not performed');
  });

  it('flags browser rendering as performed when it was used', () => {
    render(
      <AuditScopeNote
        scope={{ ...staticScope, browserRendering: true, pageSpeedInsights: true, limitations: [] }}
      />,
    );

    const row = screen.getByText('Browser rendering').closest('li');
    expect(row).toHaveTextContent('Performed');
    expect(screen.queryByText(LIMITATION)).not.toBeInTheDocument();
  });
});
