import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { LandingPage } from '../pages/LandingPage';

function LocationProbe() {
  const location = useLocation();
  return (
    <div data-testid="location">
      {location.pathname}
      {location.search}
    </div>
  );
}

function renderLanding() {
  return render(
    <MemoryRouter initialEntries={['/']}>
      <Routes>
        <Route path="/" element={<LandingPage />} />
        <Route path="/login" element={<LocationProbe />} />
        <Route path="/audits/new" element={<LocationProbe />} />
      </Routes>
    </MemoryRouter>,
  );
}

describe('LandingPage', () => {
  it('presents the SiteLens brand and URL-first audit entry point', () => {
    renderLanding();

    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent(
      /turn every crawl into a clear action plan/i,
    );
    expect(screen.getAllByText(/analyze/i).length).toBeGreaterThan(0);
    expect(screen.getByRole('textbox', { name: /website url/i })).toBeInTheDocument();
  });

  it('highlights product solutions and the technology stack', () => {
    renderLanding();

    expect(
      screen.getByRole('heading', { name: /everything you need to understand and improve search performance/i }),
    ).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: /keyword rank tracking/i }).closest('a')).toHaveAttribute(
      'href',
      '/rank-checker',
    );
    expect(screen.getByText(/React · TypeScript · Vite · Tailwind CSS/)).toBeInTheDocument();
    expect(screen.getByText(/SerpApi · DataForSEO · PageSpeed Insights/)).toBeInTheDocument();
    expect(screen.getByText(/not AI-generated estimates/i)).toBeInTheDocument();
  });

  it('normalizes a bare domain and starts the audit flow', async () => {
    const user = userEvent.setup();
    renderLanding();

    await user.type(screen.getByRole('textbox', { name: /website url/i }), 'example.com');
    await user.click(screen.getByRole('button', { name: /run free audit/i }));

    expect(screen.getByTestId('location')).toHaveTextContent(
      '/login?next=%2Faudits%2Fnew%3Furl%3Dhttps%253A%252F%252Fexample.com%26run%3D1',
    );
  });

  it('rejects an empty URL without leaving the landing page', async () => {
    const user = userEvent.setup();
    renderLanding();

    await user.click(screen.getByRole('button', { name: /run free audit/i }));

    expect(screen.getByText(/enter a valid absolute url/i)).toBeInTheDocument();
    expect(screen.queryByTestId('location')).not.toBeInTheDocument();
  });
});
