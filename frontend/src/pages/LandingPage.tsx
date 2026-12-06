import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  AlertTriangle,
  ArrowRight,
  BarChart3,
  Bot,
  CheckCircle2,
  Code2,
  Database,
  Gauge,
  Globe2,
  Info,
  Link2,
  Radar,
  ScanSearch,
  ShieldCheck,
  Sparkles,
  TrendingUp,
  Users,
  XCircle,
  Zap,
} from 'lucide-react';
import { SiteLensLogo } from '../components/brand/SiteLensLogo';
import { ScoreRing } from '../components/common/ScoreRing';
import { Button, buttonVariants } from '../components/ui/button';
import { Input } from '../components/ui/input';
import { validateAuditUrl } from '../utils/validation';
import { cn } from '../utils/utils';

const FEATURES = [
  {
    icon: ScanSearch,
    title: 'Site Audit',
    description: 'Crawl every critical page and surface broken links, missing metadata and crawl blockers with fix guidance.',
    accent: 'text-brand-purple',
  },
  {
    icon: TrendingUp,
    title: 'Rank Tracker',
    description: 'Check measured Google positions with provider failover — never an AI guess dressed up as a ranking.',
    accent: 'text-brand-indigo',
  },
  {
    icon: Link2,
    title: 'Backlinks',
    description: 'Understand domain authority, referring domains and backlink momentum from one clean view.',
    accent: 'text-brand-purple',
  },
  {
    icon: Gauge,
    title: 'Performance',
    description: 'See page weight, response time and technical signals beside the findings that actually affect them.',
    accent: 'text-brand-indigo',
  },
];

const SOLUTIONS = [
  {
    icon: TrendingUp,
    title: 'Keyword rank tracking',
    description: 'Track measured Google positions by keyword, market and device, with saved observations and history.',
    to: '/rank-checker',
    accent: 'text-brand-indigo',
  },
  {
    icon: ScanSearch,
    title: 'Technical site audits',
    description: 'Find crawl, metadata, link and structured-data issues with prioritized, plain-English fixes.',
    to: '/audits',
    accent: 'text-brand-purple',
  },
  {
    icon: Link2,
    title: 'Backlink & domain insights',
    description: 'Review domain metrics, referring domains and backlink history with provider attribution.',
    to: '/backlinks',
    accent: 'text-brand-purple',
  },
  {
    icon: Bot,
    title: 'AI search visibility',
    description: 'Inspect AI-readiness evidence, crawler access and brand visibility signals.',
    to: '/ai-visibility',
    accent: 'text-brand-indigo',
  },
  {
    icon: Globe2,
    title: 'Domain overview',
    description: 'Bring search traffic, domain signals and AI citation evidence into one view.',
    to: '/domain-overview',
    accent: 'text-brand-purple',
  },
  {
    icon: Users,
    title: 'Competitor benchmarking',
    description: 'Compare your domain with competitors to spot differences and opportunities.',
    to: '/competitors',
    accent: 'text-brand-purple',
  },
  {
    icon: Gauge,
    title: 'Site performance',
    description: 'Review page speed and technical performance signals for your site.',
    to: '/performance',
    accent: 'text-brand-indigo',
  },
  {
    icon: ShieldCheck,
    title: 'Security posture',
    description: 'Review security headers and static HTML checks with prioritized remediation guidance.',
    to: '/security-semgrep',
    accent: 'text-brand-purple',
  },
  {
    icon: BarChart3,
    title: 'SEO reports',
    description: 'Review SEO trends and create exports for sharing results with your team.',
    to: '/reports',
    accent: 'text-brand-indigo',
  },
];

const TECHNOLOGIES = [
  { label: 'Frontend', value: 'React · TypeScript · Vite · Tailwind CSS', icon: Code2 },
  { label: 'Backend', value: 'Java 21 · Spring Boot · Jsoup', icon: Zap },
  { label: 'Data', value: 'PostgreSQL · Supabase · H2 · Flyway', icon: Database },
  { label: 'SEO providers', value: 'SerpApi · DataForSEO · PageSpeed Insights', icon: BarChart3 },
];

const STEPS = [
  {
    number: '01',
    title: 'Enter a URL',
    description: 'Start with any public page. SiteLens resolves the final URL and records redirects.',
  },
  {
    number: '02',
    title: 'Run the audit',
    description: 'We analyse static HTML, metadata, links, images and technical signals, then score every check.',
  },
  {
    number: '03',
    title: 'Fix what matters',
    description: 'Filter Errors, Warnings and Notices, open a plain-English fix guide, and re-run to verify.',
  },
];

const SIGNALS = [
  { icon: XCircle, label: 'Errors', value: '3', tone: 'text-danger' },
  { icon: AlertTriangle, label: 'Warnings', value: '12', tone: 'text-warning' },
  { icon: Info, label: 'Notices', value: '24', tone: 'text-info' },
];

const MOCK_CATEGORIES = [
  { label: 'Crawlability', value: 96 },
  { label: 'Titles & headings', value: 88 },
  { label: 'Internal links', value: 79 },
  { label: 'Markup & structured data', value: 72 },
];

export function LandingPage(): JSX.Element {
  const navigate = useNavigate();
  const [url, setUrl] = useState('');
  const [error, setError] = useState<string | null>(null);

  const onSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const candidate = url.trim();
    const absolute = /^[a-z][a-z0-9+.-]*:\/\//i.test(candidate) ? candidate : `https://${candidate}`;
    const validation = validateAuditUrl(absolute);
    setError(validation);
    if (validation) return;
    navigate(`/login?next=${encodeURIComponent(`/audits/new?url=${encodeURIComponent(absolute)}&run=1`)}`);
  };

  return (
    <div className="min-h-screen bg-background text-foreground">
      <div className="pointer-events-none fixed inset-0 bg-hero-mesh opacity-80" aria-hidden="true" />
      <div className="pointer-events-none fixed inset-0 bg-grid opacity-[0.18]" aria-hidden="true" />

      <header className="relative z-10 mx-auto flex w-full max-w-7xl items-center justify-between gap-4 px-5 py-5 sm:px-8">
        <Link to="/" aria-label="SiteLens home" className="rounded-lg focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ring)]">
          <SiteLensLogo />
        </Link>
        <nav aria-label="Landing navigation" className="hidden items-center gap-7 text-sm text-muted md:flex">
          <a href="#platform" className="transition-colors hover:text-foreground">
            Platform
          </a>
          <a href="#solutions" className="transition-colors hover:text-foreground">
            Solutions
          </a>
          <a href="#how-it-works" className="transition-colors hover:text-foreground">
            How it works
          </a>
          <a href="#why-sitelens" className="transition-colors hover:text-foreground">
            Why SiteLens
          </a>
        </nav>
        <div className="flex items-center gap-2">
          <Link to="/login" className={buttonVariants({ variant: 'ghost', size: 'sm', className: 'h-10' })}>
            Sign in
          </Link>
          <Link to="/register" className={buttonVariants({ variant: 'brand', size: 'sm', className: 'h-10' })}>
            Get started
            <ArrowRight aria-hidden="true" className="h-4 w-4" />
          </Link>
        </div>
      </header>

      <main className="relative z-10">
        <section className="mx-auto grid w-full max-w-7xl gap-12 px-5 pb-16 pt-10 sm:px-8 lg:grid-cols-[1.05fr_0.95fr] lg:items-center lg:gap-16 lg:pb-24 lg:pt-16">
          <div className="animate-fade-up">
            <span className="inline-flex items-center gap-2 rounded-full border border-border bg-surface px-3 py-1.5 text-xs font-semibold text-muted">
              <Sparkles aria-hidden="true" className="h-3.5 w-3.5 text-primary" />
              Professional SEO audits, without the noise
            </span>

            <h1 className="mt-6 max-w-3xl text-balance text-4xl font-black leading-[1.05] tracking-[-0.03em] sm:text-5xl lg:text-6xl">
              Turn every crawl into a{' '}
              <span className="bg-brand-gradient bg-clip-text text-transparent">clear action plan.</span>
            </h1>

            <p className="mt-6 max-w-xl text-base leading-relaxed text-muted sm:text-lg">
              SiteLens audits the technical foundation of your website, explains what is holding it back, and gives
              your team the exact fixes to ship next.
            </p>

            <form onSubmit={onSubmit} className="mt-8 max-w-xl" noValidate>
              <div className="flex flex-col gap-2 rounded-2xl border border-border bg-card/90 p-2 shadow-card backdrop-blur-xl sm:flex-row">
                <label htmlFor="landing-url" className="sr-only">
                  Website URL
                </label>
                <div className="relative flex-1">
                  <Globe2 aria-hidden="true" className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted" />
                  <Input
                    id="landing-url"
                    type="text"
                    inputMode="url"
                    autoComplete="url"
                    value={url}
                    onChange={(event) => {
                      setUrl(event.target.value);
                      if (error) setError(null);
                    }}
                    placeholder="example.com or https://example.com/page"
                    aria-invalid={Boolean(error)}
                    aria-describedby={error ? 'landing-url-error' : undefined}
                    className="h-12 border-0 bg-transparent pl-10 text-base shadow-none focus-visible:ring-0"
                  />
                </div>
                <Button type="submit" variant="brand" size="lg" className="h-12 shrink-0">
                  Run free audit
                  <ArrowRight aria-hidden="true" className="h-4 w-4" />
                </Button>
              </div>
              {error && (
                <p id="landing-url-error" className="mt-2 px-2 text-xs font-medium text-danger">
                  {error}
                </p>
              )}
              <div className="mt-3 flex flex-wrap items-center gap-x-5 gap-y-2 px-1 text-xs text-muted">
                <span className="inline-flex items-center gap-1.5">
                  <CheckCircle2 aria-hidden="true" className="h-3.5 w-3.5 text-success" />
                  Live HTML analysis
                </span>
                <span className="inline-flex items-center gap-1.5">
                  <ShieldCheck aria-hidden="true" className="h-3.5 w-3.5 text-primary" />
                  Evidence-backed findings
                </span>
                <span className="inline-flex items-center gap-1.5">
                  <Zap aria-hidden="true" className="h-3.5 w-3.5 text-primary" />
                  Instant score
                </span>
              </div>
            </form>
          </div>

          <div className="relative animate-fade-up lg:pl-4" style={{ animationDelay: '120ms' }}>
            <div className="absolute -inset-8 rounded-[2rem] bg-brand-gradient opacity-20 blur-3xl" aria-hidden="true" />
            <div className="relative overflow-hidden rounded-2xl border border-border bg-card/90 shadow-card backdrop-blur-xl">
              <div className="flex items-center gap-2 border-b border-border/80 px-4 py-3">
                <span className="h-2.5 w-2.5 rounded-full bg-danger" />
                <span className="h-2.5 w-2.5 rounded-full bg-warning" />
                <span className="h-2.5 w-2.5 rounded-full bg-success" />
                <span className="ml-2 text-xs font-medium text-muted">sitelens.app / audits / example.com</span>
              </div>
              <div className="space-y-5 p-5 sm:p-6">
                <div className="flex items-center justify-between gap-4">
                  <div>
                    <p className="text-[0.65rem] font-bold uppercase tracking-[0.18em] text-muted">Site health</p>
                    <p className="mt-1 text-sm text-muted">Last crawl · example.com</p>
                  </div>
                  <span className="inline-flex items-center gap-1.5 rounded-full bg-success-bg px-2.5 py-1 text-xs font-semibold text-success">
                    <span className="h-1.5 w-1.5 rounded-full bg-success" />
                    Healthy
                  </span>
                </div>

                <div className="flex items-center gap-5">
                  <ScoreRing score={92} size={124} strokeWidth={10} label="Site health" />
                  <div className="min-w-0 flex-1 space-y-2.5">
                    {SIGNALS.map((signal) => (
                      <div
                        key={signal.label}
                        className="flex items-center gap-2 rounded-xl border border-border/70 bg-surface/60 px-3 py-2"
                      >
                        <signal.icon aria-hidden="true" className={cn('h-4 w-4', signal.tone)} />
                        <span className="flex-1 text-xs font-medium text-muted">{signal.label}</span>
                        <span className="text-sm font-bold tabular-nums text-foreground">{signal.value}</span>
                      </div>
                    ))}
                  </div>
                </div>

                <div className="space-y-3 rounded-xl border border-border bg-surface p-4">
                  <div className="flex items-center justify-between">
                    <p className="text-xs font-semibold text-foreground">Category health</p>
                    <p className="text-[0.65rem] text-muted">4 checks</p>
                  </div>
                  {MOCK_CATEGORIES.map((category) => (
                    <div key={category.label} className="space-y-1.5">
                      <div className="flex items-center justify-between text-[0.7rem]">
                        <span className="text-muted">{category.label}</span>
                        <span className="font-semibold tabular-nums text-foreground">{category.value}%</span>
                      </div>
                      <div className="h-1.5 overflow-hidden rounded-full bg-border">
                        <div
                          className="h-full rounded-full bg-brand-gradient"
                          style={{ width: `${category.value}%` }}
                        />
                      </div>
                    </div>
                  ))}
                </div>
              </div>
            </div>
          </div>
        </section>

        <section id="platform" className="border-y border-border/80 bg-card/35">
          <div className="mx-auto grid w-full max-w-7xl gap-4 px-5 py-10 sm:grid-cols-2 sm:px-8 lg:grid-cols-4">
            {FEATURES.map((feature) => (
              <article
                key={feature.title}
                className="glass-card hover-lift group rounded-2xl p-5"
              >
                <span className="inline-flex h-10 w-10 items-center justify-center rounded-xl bg-primary/10 ring-1 ring-primary/15">
                  <feature.icon aria-hidden="true" className={cn('h-5 w-5', feature.accent)} />
                </span>
                <h2 className="mt-4 text-base font-bold text-foreground">{feature.title}</h2>
                <p className="mt-2 text-sm leading-relaxed text-muted">{feature.description}</p>
              </article>
            ))}
          </div>
        </section>

        <section id="solutions" className="mx-auto w-full max-w-7xl px-5 py-16 sm:px-8 lg:py-24">
          <div className="grid gap-10 lg:grid-cols-[0.8fr_1.2fr] lg:items-start">
            <div className="lg:sticky lg:top-8">
              <p className="text-[0.62rem] font-bold uppercase tracking-[0.22em] text-primary">Solutions & technology</p>
              <h2 className="mt-3 text-balance text-3xl font-black tracking-tight sm:text-4xl">
                Everything you need to understand and improve search performance.
              </h2>
              <p className="mt-4 max-w-xl text-base leading-relaxed text-muted">
                From keyword positions to technical fixes, SiteLens brings your SEO workflows into one evidence-led workspace.
              </p>
              <Link
                to="/rank-checker"
                className="mt-6 inline-flex items-center gap-2 text-sm font-semibold text-primary transition-colors hover:text-primary/75"
              >
                Explore keyword rank tracking
                <ArrowRight aria-hidden="true" className="h-4 w-4" />
              </Link>
            </div>

            <div className="grid gap-3 sm:grid-cols-2">
              {SOLUTIONS.map((solution, index) => (
                <Link
                  key={solution.title}
                  to={solution.to}
                  className={cn(
                    'glass-card hover-lift group rounded-2xl p-5 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ring)]',
                    index === 0 && 'border-primary/30 bg-primary/[0.04] sm:col-span-2',
                  )}
                >
                  <div className="flex items-start justify-between gap-4">
                    <span className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-primary/10 ring-1 ring-primary/15">
                      <solution.icon aria-hidden="true" className={cn('h-5 w-5', solution.accent)} />
                    </span>
                    <ArrowRight aria-hidden="true" className="mt-1 h-4 w-4 text-muted transition-transform group-hover:translate-x-1" />
                  </div>
                  <h3 className="mt-4 text-base font-bold text-foreground">{solution.title}</h3>
                  <p className="mt-2 text-sm leading-relaxed text-muted">{solution.description}</p>
                </Link>
              ))}
            </div>
          </div>

          <div id="technology" className="mt-12 rounded-2xl border border-border/80 bg-card/60 p-5 sm:p-7">
            <div className="flex flex-col gap-2 sm:flex-row sm:items-end sm:justify-between">
              <div>
                <p className="text-[0.62rem] font-bold uppercase tracking-[0.22em] text-primary">Under the hood</p>
                <h3 className="mt-2 text-xl font-bold tracking-tight text-foreground">Built on a modern, provider-backed stack.</h3>
              </div>
              <p className="max-w-lg text-sm leading-relaxed text-muted">
                Rank checks use measured SERP data from SerpApi or DataForSEO—not AI-generated estimates.
              </p>
            </div>
            <div className="mt-6 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
              {TECHNOLOGIES.map((technology) => (
                <div key={technology.label} className="rounded-xl border border-border/70 bg-surface/70 p-4">
                  <div className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-muted">
                    <technology.icon aria-hidden="true" className="h-4 w-4 text-primary" />
                    {technology.label}
                  </div>
                  <p className="mt-2 text-sm font-semibold leading-relaxed text-foreground">{technology.value}</p>
                </div>
              ))}
            </div>
          </div>
        </section>

        <section id="how-it-works" className="mx-auto w-full max-w-7xl px-5 py-16 sm:px-8 lg:py-24">
          <div className="max-w-2xl">
            <p className="text-[0.62rem] font-bold uppercase tracking-[0.22em] text-primary">How it works</p>
            <h2 className="mt-3 text-balance text-3xl font-black tracking-tight sm:text-4xl">
              From URL to a prioritised fix list in minutes.
            </h2>
            <p className="mt-4 text-base leading-relaxed text-muted">
              No black boxes. Every finding carries its source, expected value and a plain-English recommendation.
            </p>
          </div>
          <div className="mt-10 grid gap-4 lg:grid-cols-3">
            {STEPS.map((step) => (
              <article key={step.number} className="glass-card relative overflow-hidden rounded-2xl p-6">
                <span className="text-4xl font-black tracking-tighter text-primary/25">{step.number}</span>
                <h3 className="mt-4 text-lg font-bold text-foreground">{step.title}</h3>
                <p className="mt-2 text-sm leading-relaxed text-muted">{step.description}</p>
              </article>
            ))}
          </div>
        </section>

        <section id="why-sitelens" className="mx-auto w-full max-w-7xl px-5 pb-16 sm:px-8 lg:pb-24">
          <div className="glass-card overflow-hidden rounded-2xl p-6 sm:p-10">
            <div className="grid gap-8 lg:grid-cols-[1fr_1fr] lg:items-center">
              <div>
                <span className="inline-flex items-center gap-2 rounded-full bg-primary-bg px-3 py-1.5 text-xs font-semibold text-primary">
                  <Radar aria-hidden="true" className="h-3.5 w-3.5" />
                  Built for teams that ship
                </span>
                <h2 className="mt-4 text-balance text-3xl font-black tracking-tight sm:text-4xl">
                  Evidence over estimates.
                </h2>
                <p className="mt-4 max-w-xl text-sm leading-relaxed text-muted sm:text-base">
                  Rank checks come from measured SERP providers. Technical checks state exactly what was analysed.
                  When something is unavailable, SiteLens says so instead of inventing a number.
                </p>
              </div>
              <div className="grid gap-3 sm:grid-cols-2">
                {[
                  ['Measured SERP data', 'SerpApi and DataForSEO routing'],
                  ['Plain-English fixes', 'Recommendation beside every issue'],
                  ['Severity that matters', 'Errors, warnings and notices'],
                  ['One workspace', 'Audits, rankings, backlinks, reports'],
                ].map(([title, description]) => (
                  <div key={title} className="rounded-xl border border-border/80 bg-surface/60 p-4">
                    <CheckCircle2 aria-hidden="true" className="h-4 w-4 text-success" />
                    <p className="mt-2 text-sm font-semibold text-foreground">{title}</p>
                    <p className="mt-1 text-xs leading-relaxed text-muted">{description}</p>
                  </div>
                ))}
              </div>
            </div>
          </div>
        </section>

        <section className="mx-auto w-full max-w-7xl px-5 pb-20 sm:px-8">
          <div className="relative overflow-hidden rounded-2xl bg-primary p-8 text-center text-primary-foreground shadow-glow sm:p-12">
            <div className="relative">
              <p className="text-[0.65rem] font-bold uppercase tracking-[0.22em] text-primary-foreground/70">
                Analyze · Optimize · Rank
              </p>
              <h2 className="mt-3 text-balance text-3xl font-black tracking-tight text-primary-foreground sm:text-4xl">
                Find out what your site is hiding.
              </h2>
              <p className="mx-auto mt-3 max-w-xl text-sm text-primary-foreground/80 sm:text-base">
                Run a free site audit and get a prioritised list of fixes in minutes.
              </p>
              <div className="mt-7 flex flex-wrap items-center justify-center gap-3">
                <Link
                  to="/register"
                  className={buttonVariants({ variant: 'secondary', size: 'lg', className: 'border-border bg-background text-foreground hover:bg-surface-elevated' })}
                >
                  Create a free account
                  <ArrowRight aria-hidden="true" className="h-4 w-4" />
                </Link>
                <Link
                  to="/login"
                  className={buttonVariants({ variant: 'outline', size: 'lg', className: 'border-primary-foreground/40 text-primary-foreground hover:bg-primary-foreground/10' })}
                >
                  Sign in to workspace
                </Link>
              </div>
            </div>
          </div>
        </section>
      </main>

      <footer className="relative z-10 border-t border-border">
        <div className="mx-auto flex w-full max-w-7xl flex-col items-center justify-between gap-4 px-5 py-6 text-xs text-muted sm:flex-row sm:px-8">
          <SiteLensLogo compact />
          <p>© {new Date().getFullYear()} SiteLens. Analyze · Optimize · Rank.</p>
          <Link to="/settings" className="transition-colors hover:text-foreground">
            Provider settings
          </Link>
        </div>
      </footer>
    </div>
  );
}
