import { describe, expect, it } from 'vitest';
import { getPageMeta, NAV_ITEMS, showsAuditSearch } from '../app/routes';

describe('checker routes', () => {
  it('exposes the SiteLens workspace navigation', () => {
    expect(NAV_ITEMS).toEqual(
      expect.arrayContaining([
        expect.objectContaining({ label: 'Dashboard', to: '/dashboard' }),
        expect.objectContaining({ label: 'Site Audit', to: '/audits' }),
        expect.objectContaining({ label: 'Backlinks', to: '/backlinks' }),
        expect.objectContaining({ label: 'Domain Overview', to: '/domain-overview' }),
        expect.objectContaining({ label: 'AI Visibility', to: '/ai-visibility' }),
        expect.objectContaining({ label: 'Competitors', to: '/competitors' }),
        expect.objectContaining({ label: 'Performance', to: '/performance' }),
        expect.objectContaining({ label: 'Rank Tracker', to: '/rank-checker' }),
      ]),
    );
    expect(NAV_ITEMS).not.toEqual(
      expect.arrayContaining([expect.objectContaining({ label: 'Keyword Tracker' })]),
    );
  });

  it('returns page metadata for the checker and legacy paths', () => {
    expect(getPageMeta('/rank-checker').title).toBe('Rank Tracker');
    expect(getPageMeta('/backlinks').title).toBe('Backlinks & Authority');
    expect(getPageMeta('/domain-overview').title).toBe('Domain Overview');
    expect(getPageMeta('/authority-checker').title).toBe('Backlinks & Authority');
    expect(getPageMeta('/domains').title).toBe('Backlinks & Authority');
    expect(getPageMeta('/keywords').title).toBe('Rank Tracker');
    expect(getPageMeta('/performance').title).toBe('Performance');
    expect(getPageMeta('/ai-visibility').title).toBe('AI Visibility');
    expect(getPageMeta('/competitors').title).toBe('Competitor Benchmark');
  });

  it('keeps the audit filter scoped to audit pages', () => {
    expect(showsAuditSearch('/rank-checker')).toBe(false);
    expect(showsAuditSearch('/backlinks')).toBe(false);
    expect(showsAuditSearch('/audits')).toBe(true);
    expect(showsAuditSearch('/dashboard')).toBe(true);
  });
});
