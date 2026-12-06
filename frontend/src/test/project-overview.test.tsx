import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthGatekeeperProvider } from '../components/gate/AuthGatekeeper';
import { ProjectOverview } from '../pages/dashboard/ProjectOverview';
import { api } from '../services/api/endpoints';

vi.mock('../services/api/endpoints', () => ({
  api: { createAudit: vi.fn() },
}));

const auditReport = {
  id: 'audit-123',
  url: 'https://example.com',
  finalUrl: 'https://example.com/',
  checkedAt: '2026-11-06T09:00:00Z',
  seoScore: 82,
};

beforeEach(() => {
  window.localStorage.clear();
  vi.mocked(api.createAudit).mockReset();
  vi.mocked(api.createAudit).mockResolvedValue(auditReport as never);
});

describe('ProjectOverview', () => {
  it('creates a project by running and recording its initial audit', async () => {
    const user = userEvent.setup();
    const onCreated = vi.fn();
    render(
      <MemoryRouter>
        <AuthGatekeeperProvider>
          <ProjectOverview onCreated={onCreated} />
        </AuthGatekeeperProvider>
      </MemoryRouter>,
    );

    await user.click(screen.getByRole('button', { name: 'Create project' }));
    await user.type(screen.getByLabelText('Domain'), 'example.com');
    await user.type(screen.getByLabelText('Project name'), 'Example');
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Create project' }));

    expect(api.createAudit).toHaveBeenCalledWith({ url: 'https://example.com' });
    expect(await screen.findByText('Example')).toBeInTheDocument();
    expect(screen.getByText('82/100')).toBeInTheDocument();
    expect(JSON.parse(window.localStorage.getItem('sitelens.projects.v1') ?? '[]')).toEqual([
      expect.objectContaining({ name: 'Example', auditId: 'audit-123', siteHealth: 82 }),
    ]);
    expect(onCreated).toHaveBeenCalledOnce();
  });
});