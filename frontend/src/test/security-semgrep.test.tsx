import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { SecuritySemgrepPage } from '../pages/security-semgrep/SecuritySemgrepPage';
import type { SecurityScanResponse } from '../types/api';

const response: SecurityScanResponse = {
  requestedUrl: 'https://example.com/',
  finalUrl: 'https://example.com/',
  checkedAt: '2026-11-04T10:00:00Z',
  score: 64,
  grade: 'D',
  summary: { critical: 0, high: 2, medium: 1, low: 0, passed: 4, total: 7 },
  engine: {
    name: 'SiteLens Semgrep Ruleset',
    mode: 'static-html+headers',
    rulesEvaluated: 21,
    description: 'Deterministic rules over fetched HTML and response headers.',
  },
  headers: [
    {
      key: 'content-security-policy',
      label: 'Content-Security-Policy',
      status: 'missing',
      value: null,
      expected: 'A restrictive policy.',
      severity: 'high',
      owasp: 'A05:2021 Security Misconfiguration',
      why: 'CSP reduces cross-site scripting impact.',
      recommendation: 'Send an explicit policy.',
      snippet: "Content-Security-Policy: default-src 'self'",
    },
    {
      key: 'strict-transport-security',
      label: 'Strict-Transport-Security',
      status: 'present',
      value: 'max-age=31536000',
      expected: 'At least 180 days.',
      severity: 'high',
      owasp: 'A02:2021 Cryptographic Failures',
      why: 'HSTS forces HTTPS.',
      recommendation: 'Keep the long max-age.',
      snippet: 'Strict-Transport-Security: max-age=31536000',
    },
  ],
  findings: [
    {
      ruleId: 'SEC-HEADER-CONTENT_SECURITY_POLICY',
      title: 'Content-Security-Policy',
      severity: 'high',
      owasp: 'A05:2021 Security Misconfiguration',
      category: 'headers',
      evidence: 'Response header not present.',
      recommendation: 'Send an explicit policy.',
      snippet: "Content-Security-Policy: default-src 'self'",
    },
  ],
  limitations: ['Only fetched HTML and headers were evaluated.'],
};

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('SecuritySemgrepPage', () => {
  it('validates the URL before scanning', async () => {
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();

    render(<SecuritySemgrepPage />);
    await user.type(screen.getByLabelText(/page url/i), 'not a url');
    await user.click(screen.getByRole('button', { name: /run security scan/i }));

    expect(screen.getByText(/enter a valid absolute url/i)).toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('renders header evidence, OWASP risks and copyable code recommendations', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({
        ok: true,
        status: 200,
        text: async () => JSON.stringify(response),
      }),
    );
    const user = userEvent.setup();

    render(<SecuritySemgrepPage />);
    await user.type(screen.getByLabelText(/page url/i), 'https://example.com');
    await user.click(screen.getByRole('button', { name: /run security scan/i }));

    expect(await screen.findByText('Grade D')).toBeInTheDocument();
    expect(screen.getByText('Security header matrix')).toBeInTheDocument();
    expect(screen.getByText('OWASP risk map')).toBeInTheDocument();
    expect(screen.getAllByText('A05:2021 Security Misconfiguration').length).toBeGreaterThan(0);
    expect(screen.getByText('Code recommendations')).toBeInTheDocument();
    expect(screen.getByText('Only fetched HTML and headers were evaluated.')).toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: /copy .* fix/i }).length).toBeGreaterThan(0);
  });
});
