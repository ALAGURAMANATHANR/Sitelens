import { useState } from 'react';
import { fireEvent, render, screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { FindingsAccordion } from '../pages/audits/components/FindingsAccordion';
import type { AuditCategory, AuditFinding } from '../types/api';

const categories: AuditCategory[] = [
  { key: 'metadata', label: 'Meta & Indexability', score: 86, weight: 16, maxScore: 100 },
  { key: 'titles', label: 'Titles & Headings', score: 96, weight: 16, maxScore: 100 },
];

const errorFinding: AuditFinding = {
  id: 'meta-description',
  category: 'metadata',
  label: 'Meta description',
  severity: 'critical',
  priority: 'error',
  message: 'No meta description was found.',
  recommendation: 'Add a unique meta description that summarises the page.',
  actual: null,
  expected: 'A meta description',
  source: 'static-html',
  requires: 'none',
  why: 'Search engines may generate a less relevant snippet when a description is missing.',
  affected: ['https://microsoft.ai/'],
};

const warningFinding: AuditFinding = {
  id: 'title-length',
  category: 'titles',
  label: 'Title tag length',
  severity: 'warning',
  priority: 'warning',
  message: 'Title is 19 characters; the recommended range is 30–60.',
  recommendation: 'Lengthen the title to at least 30 characters.',
  actual: '19',
  expected: '30–60 characters',
  source: 'static-html',
  requires: 'none',
  why: 'Short titles can waste available search-result space.',
  affected: null,
};

function Harness({ findings }: { findings: AuditFinding[] }): JSX.Element {
  const [openGroups, setOpenGroups] = useState<string[]>([]);
  const toggleGroup = (groupId: string) =>
    setOpenGroups((current) =>
      current.includes(groupId) ? current.filter((id) => id !== groupId) : [...current, groupId],
    );

  return (
    <FindingsAccordion
      findings={findings}
      categories={categories}
      openGroups={openGroups}
      onToggleGroup={toggleGroup}
    />
  );
}

describe('FindingsAccordion', () => {
  it('keeps issue lists inline until a severity group is expanded', () => {
    render(<Harness findings={[errorFinding]} />);

    expect(screen.getByRole('heading', { name: 'By severity' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'By category' })).toBeInTheDocument();
    expect(screen.queryByText('Meta description')).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /^Errors/ }));

    expect(screen.getByRole('button', { name: /Meta description/ })).toHaveAttribute(
      'aria-expanded',
      'false',
    );
  });

  it('reveals affected URLs, severity, health impact and fix guidance inline', () => {
    render(<Harness findings={[errorFinding]} />);

    fireEvent.click(screen.getByRole('button', { name: /^Errors/ }));
    fireEvent.click(screen.getByRole('button', { name: /Meta description/ }));

    const detail = screen.getByRole('region', { name: /Meta description/ });
    expect(detail).toHaveTextContent('Error');
    expect(detail).toHaveTextContent('1 captured reference');
    expect(detail).toHaveTextContent('https://microsoft.ai/');
    expect(detail).toHaveTextContent('Up to -16 pts');
    expect(detail).toHaveTextContent('Full 16-point category weight is at risk.');
    expect(detail).toHaveTextContent('Search engines may generate a less relevant snippet');

    const disclosure = within(detail).getByText('How to fix it').closest('details');
    expect(disclosure).not.toBeNull();
    expect(disclosure).toHaveTextContent(errorFinding.recommendation as string);
    expect(disclosure).toHaveTextContent('A meta description');
  });

  it('expands categories without leaving the report and keeps issue state when collapsed', () => {
    render(<Harness findings={[errorFinding, warningFinding]} />);

    const errors = screen.getByRole('button', { name: /^Errors/ });
    fireEvent.click(errors);
    fireEvent.click(screen.getByRole('button', { name: /Meta description/ }));
    expect(screen.getByRole('button', { name: /Meta description/ })).toHaveAttribute(
      'aria-expanded',
      'true',
    );

    fireEvent.click(errors);
    expect(screen.queryByRole('button', { name: /Meta description/ })).not.toBeInTheDocument();
    fireEvent.click(errors);
    expect(screen.getByRole('button', { name: /Meta description/ })).toHaveAttribute(
      'aria-expanded',
      'true',
    );

    fireEvent.click(screen.getByRole('button', { name: /^Meta & Indexability/ }));
    expect(screen.getByText('86/100 category score · weight 16')).toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: /Meta description/ })).toHaveLength(2);

    fireEvent.click(screen.getByRole('button', { name: /^Warnings/ }));
    expect(screen.getByRole('button', { name: /Title tag length/ })).toBeInTheDocument();
  });

  it('renders a notice with the blue informational badge', () => {
    const notice: AuditFinding = {
      ...warningFinding,
      id: 'x-frame-options',
      category: 'technical',
      label: 'X-Frame-Options',
      severity: 'info',
      priority: 'notice',
      message: 'The x-frame-options response header is missing.',
      recommendation: 'Set X-Frame-Options to DENY or SAMEORIGIN.',
      affected: [],
    };
    render(<Harness findings={[notice]} />);

    fireEvent.click(screen.getByRole('button', { name: /^Notices/ }));
    const issue = screen.getByRole('button', { name: /X-Frame-Options/ });
    expect(within(issue).getByText('Notice')).toBeInTheDocument();

    fireEvent.click(issue);
    expect(screen.getByRole('region', { name: /X-Frame-Options/ })).toHaveTextContent(
      'No score impact',
    );
  });
});
