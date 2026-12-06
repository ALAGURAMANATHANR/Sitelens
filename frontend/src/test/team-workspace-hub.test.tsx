import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { TeamWorkspaceHub } from '../pages/dashboard/TeamWorkspaceHub';
import type { AuditReport } from '../types/api';

const audit = {
  id: 'audit-1',
  url: 'https://example.com',
  finalUrl: 'https://example.com/',
  checkedAt: '2026-11-09T10:00:00Z',
  seoScore: 82,
  findings: [
    {
      id: 'missing-title',
      category: 'metadata',
      label: 'Missing page title',
      severity: 'critical',
      priority: 'error',
      message: 'Add a descriptive title to the page.',
    },
  ],
  aiCrawlers: [
    { key: 'gptbot', bot: 'GPTBot', status: 'allowed' },
    { key: 'claudebot', bot: 'ClaudeBot', status: 'blocked' },
  ],
} as unknown as AuditReport;

beforeEach(() => {
  window.localStorage.clear();
});

afterEach(() => {
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

describe('TeamWorkspaceHub', () => {
  it('uses available metrics, exposes unavailable data, and manages role workflow locally', () => {
    render(<TeamWorkspaceHub domain={null} audit={audit} recentAudits={[]} />);

    expect(screen.getAllByText('Unavailable').length).toBeGreaterThan(0);
    expect(screen.getByText('1/2')).toBeInTheDocument();
    expect(screen.getByText('Live answer citations are not measured')).toBeInTheDocument();
    expect(screen.getByText('No findings assigned to this role.')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /show all roles/i }));
    expect(screen.getByText('Missing page title')).toBeInTheDocument();

    fireEvent.change(screen.getByRole('combobox', { name: 'Status for Missing page title' }), {
      target: { value: 'In progress' },
    });
    expect(screen.getByText('1 in progress')).toBeInTheDocument();

    const stored = JSON.parse(window.localStorage.getItem('sitelens.team-dashboard.v1') ?? '{}');
    expect(stored.workflows['audit-1:missing-title']).toEqual({
      role: 'Content lead',
      status: 'In progress',
    });
  });

  it('exports the current dashboard view as CSV and JSON', () => {
    const downloadNames: string[] = [];
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      downloadNames.push(this.download);
    });
    vi.stubGlobal('URL', {
      ...URL,
      createObjectURL: vi.fn(() => 'blob:dashboard-export'),
      revokeObjectURL: vi.fn(),
    });

    render(<TeamWorkspaceHub domain={null} audit={audit} recentAudits={[]} />);
    fireEvent.click(screen.getByRole('button', { name: 'CSV' }));
    fireEvent.click(screen.getByRole('button', { name: 'JSON' }));

    expect(downloadNames).toEqual([
      expect.stringMatching(/^sitelens-team-dashboard-.*\.csv$/),
      expect.stringMatching(/^sitelens-team-dashboard-.*\.json$/),
    ]);
  });
});
