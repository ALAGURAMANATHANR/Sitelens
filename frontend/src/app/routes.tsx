import type { LucideIcon } from 'lucide-react';
import {
  BarChart3,
  Bot,
  ClipboardCheck,
  Gauge,
  Globe,
  LayoutDashboard,
  Search,
  Settings,
  ShieldAlert,
  TrendingUp,
  Users,
} from 'lucide-react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { AiVisibilityPage } from '../pages/ai-visibility/AiVisibilityPage';
import { AuditReportPage } from '../pages/audits/AuditReportPage';
import { NewAuditPage } from '../pages/audits/NewAuditPage';
import { SiteAuditPage } from '../pages/audits/SiteAuditPage';
import { BacklinksPage } from '../pages/backlinks/BacklinksPage';
import { CompetitorsPage } from '../pages/competitors/CompetitorsPage';
import { DashboardPage } from '../pages/dashboard/DashboardPage';
import { DomainOverviewPage } from '../pages/domain-overview/DomainOverviewPage';
import { PerformancePage } from '../pages/performance/PerformancePage';
import { RankCheckerPage } from '../pages/rank-checker/RankCheckerPage';
import { ReportsPage } from '../pages/reports/ReportsPage';
import { SecuritySemgrepPage } from '../pages/security-semgrep/SecuritySemgrepPage';
import { SettingsPage } from '../pages/settings/SettingsPage';
import { NotFoundPage } from '../pages/NotFoundPage';

export type NavGroup = 'workspace' | 'tools' | 'account';

export interface NavItem {
  label: string;
  to: string;
  icon: LucideIcon;
  /** Match the path exactly (used for the index route). */
  end?: boolean;
  group: NavGroup;
  description?: string;
}

export const NAV_ITEMS: NavItem[] = [
  {
    label: 'Dashboard',
    to: '/dashboard',
    icon: LayoutDashboard,
    end: true,
    group: 'workspace',
    description: 'Site health at a glance',
  },
  {
    label: 'Site Audit',
    to: '/audits',
    icon: ClipboardCheck,
    group: 'workspace',
    description: 'Crawl and fix issues',
  },
  {
    label: 'Backlinks',
    to: '/backlinks',
    icon: Globe,
    group: 'workspace',
    description: 'Authority and referring domains',
  },
  {
    label: 'Domain Overview',
    to: '/domain-overview',
    icon: Search,
    group: 'workspace',
    description: 'Search traffic and AI citations',
  },
  {
    label: 'AI Visibility',
    to: '/ai-visibility',
    icon: Bot,
    group: 'workspace',
    description: 'Prompts, brand evidence and AI crawlers',
  },
  {
    label: 'Security',
    to: '/security-semgrep',
    icon: ShieldAlert,
    group: 'tools',
    description: 'Headers, OWASP risks and code fixes',
  },
  {
    label: 'Competitors',
    to: '/competitors',
    icon: Users,
    group: 'tools',
    description: 'Benchmark up to three competitor sites',
  },
  {
    label: 'Performance',
    to: '/performance',
    icon: Gauge,
    group: 'workspace',
    description: 'Speed and technical signals',
  },
  {
    label: 'Rank Tracker',
    to: '/rank-checker',
    icon: TrendingUp,
    group: 'tools',
    description: 'Measured keyword positions',
  },
  {
    label: 'Reports',
    to: '/reports',
    icon: BarChart3,
    group: 'tools',
    description: 'Trends and exports',
  },
  {
    label: 'Settings',
    to: '/settings',
    icon: Settings,
    group: 'account',
    description: 'Providers and appearance',
  },
];

export interface Crumb {
  label: string;
  to?: string;
}

export interface PageMeta {
  title: string;
  crumbs: Crumb[];
}

const DASHBOARD_CRUMB: Crumb = { label: 'Dashboard', to: '/dashboard' };

/** Route metadata for the Topbar title + breadcrumbs. */
export function getPageMeta(pathname: string): PageMeta {
  const path = pathname.replace(/\/+$/, '') || '/';
  const segments = path.split('/').filter(Boolean);

  if (path === '/' || path === '/dashboard') {
    return { title: 'Dashboard', crumbs: [{ label: 'Dashboard' }] };
  }

  const [first, second] = segments;

  if (first === 'audits') {
    if (!second) {
      return { title: 'Site Audit', crumbs: [DASHBOARD_CRUMB, { label: 'Site Audit' }] };
    }
    if (second === 'new') {
      return {
        title: 'New site audit',
        crumbs: [DASHBOARD_CRUMB, { label: 'Site Audit', to: '/audits' }, { label: 'New audit' }],
      };
    }
    return {
      title: 'Audit report',
      crumbs: [DASHBOARD_CRUMB, { label: 'Site Audit', to: '/audits' }, { label: 'Report' }],
    };
  }

  if (first === 'domain-overview') {
    return {
      title: 'Domain Overview',
      crumbs: [DASHBOARD_CRUMB, { label: 'Domain Overview' }],
    };
  }

  if (first === 'backlinks' || first === 'authority-checker' || first === 'domains') {
    return {
      title: 'Backlinks & Authority',
      crumbs: [DASHBOARD_CRUMB, { label: 'Backlinks' }],
    };
  }

  if (first === 'ai-visibility') {
    return {
      title: 'AI Visibility',
      crumbs: [DASHBOARD_CRUMB, { label: 'AI Visibility' }],
    };
  }

  if (first === 'security-semgrep') {
    return {
      title: 'Security Posture',
      crumbs: [DASHBOARD_CRUMB, { label: 'Security' }],
    };
  }

  if (first === 'competitors') {
    return {
      title: 'Competitor Benchmark',
      crumbs: [DASHBOARD_CRUMB, { label: 'Competitors' }],
    };
  }

  if (first === 'performance') {
    return { title: 'Performance', crumbs: [DASHBOARD_CRUMB, { label: 'Performance' }] };
  }

  if (first === 'rank-checker' || first === 'keywords') {
    return {
      title: 'Rank Tracker',
      crumbs: [DASHBOARD_CRUMB, { label: 'Rank Tracker' }],
    };
  }

  if (first === 'reports') {
    return { title: 'Reports', crumbs: [DASHBOARD_CRUMB, { label: 'Reports' }] };
  }

  if (first === 'settings') {
    return { title: 'Settings', crumbs: [DASHBOARD_CRUMB, { label: 'Settings' }] };
  }

  return { title: 'Not found', crumbs: [DASHBOARD_CRUMB, { label: 'Not found' }] };
}

/** The global audit filter only makes sense on pages that list audits. */
export function showsAuditSearch(pathname: string): boolean {
  const path = pathname.replace(/\/+$/, '') || '/';
  return path === '/dashboard' || path === '/audits';
}

export function AppRoutes(): JSX.Element {
  return (
    <Routes>
      <Route path="/" element={<Navigate to="/dashboard" replace />} />
      <Route path="/dashboard" element={<DashboardPage />} />
      <Route path="/domain-overview" element={<DomainOverviewPage />} />
      <Route path="/audits" element={<SiteAuditPage />} />
      <Route path="/audits/new" element={<NewAuditPage />} />
      <Route path="/audits/:id" element={<AuditReportPage />} />
      <Route path="/backlinks" element={<BacklinksPage />} />
      <Route path="/authority-checker" element={<Navigate to="/backlinks" replace />} />
      <Route path="/domains" element={<Navigate to="/backlinks" replace />} />
      <Route path="/ai-visibility" element={<AiVisibilityPage />} />
      <Route path="/security-semgrep" element={<SecuritySemgrepPage />} />
      <Route path="/competitors" element={<CompetitorsPage />} />
      <Route path="/performance" element={<PerformancePage />} />
      <Route path="/rank-checker" element={<RankCheckerPage />} />
      <Route path="/keywords" element={<Navigate to="/rank-checker" replace />} />
      <Route path="/keywords/:keywordKey" element={<Navigate to="/rank-checker" replace />} />
      <Route path="/reports" element={<ReportsPage />} />
      <Route path="/settings" element={<SettingsPage />} />
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}
