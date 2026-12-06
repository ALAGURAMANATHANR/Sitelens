import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthGatekeeperProvider } from '../components/gate/AuthGatekeeper';
import { AiVisibilityPage } from '../pages/ai-visibility/AiVisibilityPage';
import type { AiVisibilityResponse } from '../types/api';

const response: AiVisibilityResponse = {
  requestedUrl: 'https://example.com/pricing',
  finalUrl: 'https://example.com/pricing',
  checkedAt: '2026-11-03T10:00:00Z',
  brand: {
    name: 'Acme Labs',
    domain: 'example.com',
    source: 'og:site_name',
    mentions: { title: 1, description: 1, h1: 1, headings: 2, body: 4 },
    signals: ['og:site_name'],
  },
  readinessScore: 80,
  readinessSignals: [
    { label: 'AI crawlers allowed', present: false, detail: '4 allowed, 1 blocked, 0 unknown of 5 AI crawlers' },
    { label: 'Brand in title', present: true, detail: 'The page title mentions the brand.' },
  ],
  crawlers: [
    {
      key: 'chatgpt-gptbot',
      bot: 'GPTBot',
      engine: 'ChatGPT / OpenAI',
      surface: 'OpenAI crawler',
      status: 'allowed',
      explicit: true,
      rule: null,
      note: 'Explicitly allowed.',
    },
    {
      key: 'claude-claudebot',
      bot: 'ClaudeBot',
      engine: 'Claude / Anthropic',
      surface: 'Anthropic crawler',
      status: 'blocked',
      explicit: true,
      rule: '/',
      note: 'Blocked by robots.txt.',
    },
  ],
  prompts: [
    {
      id: 'brand-definition',
      prompt: 'What is Acme Labs?',
      intent: 'Brand definition',
      sourceSignals: ['Brand appears in the page title.'],
      citations: [],
    },
  ],
  measurement: {
    status: 'unavailable',
    summary: 'No provider is configured.',
    engines: [
      { key: 'chatgpt', label: 'ChatGPT', status: 'not-configured', reason: 'No ChatGPT provider.' },
    ],
  },
  limitations: ['Live citations are not measured.'],
};

beforeEach(() => {
  window.localStorage.clear();
});

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('AiVisibilityPage', () => {
  it('validates the URL before calling the API', async () => {
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
    const user = userEvent.setup();

    render(
      <MemoryRouter>
        <AuthGatekeeperProvider>
          <AiVisibilityPage />
        </AuthGatekeeperProvider>
      </MemoryRouter>,
    );

    await user.type(screen.getByLabelText(/page url/i), 'not a url');
    await user.click(screen.getByRole('button', { name: /check ai visibility/i }));

    expect(screen.getByText(/enter a valid absolute url/i)).toBeInTheDocument();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('renders the crawler matrix and explicitly unmeasured citations', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({
        ok: true,
        status: 200,
        text: async () => JSON.stringify(response),
      }),
    );
    const user = userEvent.setup();

    render(
      <MemoryRouter>
        <AuthGatekeeperProvider>
          <AiVisibilityPage />
        </AuthGatekeeperProvider>
      </MemoryRouter>,
    );

    await user.type(screen.getByLabelText(/page url/i), 'https://example.com/pricing');
    await user.click(screen.getByRole('button', { name: /check ai visibility/i }));

    expect(await screen.findByText('Acme Labs')).toBeInTheDocument();
    expect(screen.getByText('GPTBot')).toBeInTheDocument();
    expect(screen.getByText('ClaudeBot')).toBeInTheDocument();
    expect(screen.getByText('Citations not measured')).toBeInTheDocument();
    expect(screen.getByText('What is Acme Labs?')).toBeInTheDocument();
    expect(screen.getAllByText(/no measured answer citation/i)).toHaveLength(1);
  });
});
