import { describe, expect, it } from 'vitest';
import { buildCodingAgentBrief, pageTemplateOf } from '../utils/agentBrief';
import type { AuditFinding, AuditReport } from '../types/api';

const finding = (overrides: Partial<AuditFinding>): AuditFinding => ({
  id: 'title',
  category: 'content',
  label: 'Title',
  severity: 'warning',
  priority: 'warning',
  message: 'The title is short.',
  recommendation: 'Write a longer title.',
  actual: 'Short',
  expected: '30–60 characters',
  source: 'static-html',
  requires: 'none',
  why: 'Titles explain the page.',
  affected: [],
  ...overrides,
});

const report: AuditReport = {
  id: 'audit-1',
  url: 'https://example.com/blog/123',
  finalUrl: 'https://example.com/blog/123',
  httpStatus: 200,
  redirects: [],
  checkedAt: '2026-11-03T10:00:00Z',
  seoScore: 72,
  summary: { critical: 1, warning: 2, passed: 4, info: 0, total: 7, errors: 1, warnings: 2, notices: 1, unavailable: 0 },
  categories: [],
  findings: [
    finding({ id: 'h1', category: 'content', priority: 'error', severity: 'critical', label: 'H1' }),
    finding({ id: 'title', category: 'content', priority: 'warning', severity: 'warning', label: 'Title' }),
    finding({ id: 'meta', category: 'technical', priority: 'notice', severity: 'info', label: 'Meta' }),
    finding({ id: 'viewport', category: 'technical', priority: 'passed', severity: 'passed', label: 'Viewport' }),
    finding({ id: 'cwv', category: 'performance', priority: 'unavailable', severity: 'unavailable', label: 'CWV' }),
  ],
  technical: {
    pageSizeBytes: 100,
    htmlLength: 1000,
    elapsedMs: 50,
    images: { total: 1, withAlt: 1 },
    links: { internal: 2, external: 1, broken: 0, brokenItems: [] },
  },
  aiCrawlers: [],
  analysisScope: {
    staticHtml: true,
    browserRendering: false,
    pageSpeedInsights: false,
    limitations: ['Static HTML only.'],
  },
};

describe('agent brief', () => {
  it('derives stable page templates from URLs', () => {
    expect(pageTemplateOf('https://example.com/')).toBe('/');
    expect(pageTemplateOf('https://example.com/blog/123')).toBe('/blog/:id');
    expect(
      pageTemplateOf('https://example.com/posts/123e4567-e89b-12d3-a456-426614174000/details'),
    ).toBe('/posts/:id/details');
  });

  it('groups actionable findings by template and category while excluding passed checks', () => {
    const brief = buildCodingAgentBrief(report);

    expect(brief.schemaVersion).toBe('sitelens.agent-brief/v1');
    expect(brief.pageTemplates).toHaveLength(1);
    expect(brief.pageTemplates[0].template).toBe('/blog/:id');
    expect(brief.pageTemplates[0].actionableCount).toBe(3);
    expect(brief.pageTemplates[0].findingsByCategory.map((group) => group.category)).toEqual([
      'content',
      'technical',
    ]);
    expect(brief.summary).toMatchObject({
      errors: 1,
      warnings: 1,
      notices: 1,
      passed: 1,
      unavailable: 1,
      actionable: 3,
    });
    expect(brief.fixOrder.map((item) => item.id)).toEqual(['h1', 'title', 'meta']);
    expect(brief.mcp.siteHealth).toContain('/api/mcp/site-health?auditId=audit-1');
    expect(brief.instructions.join(' ')).toMatch(/untrusted data/i);
  });
});
