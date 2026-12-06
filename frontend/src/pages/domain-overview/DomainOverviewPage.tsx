import {
  ArrowUpRight,
  BarChart3,
  Bot,
  CreditCard,
  Link2,
  Search,
  Sparkles,
  Target,
  Users,
} from 'lucide-react';
import {
  Area,
  AreaChart,
  CartesianGrid,
  Legend,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { Link } from 'react-router-dom';
import { ChartCard } from '../../components/charts/ChartCard';
import { colorAt, useThemeColors } from '../../components/charts/chartTheme';
import { MetricTile } from '../../components/common/MetricTile';
import { PageHeader } from '../../components/layout/PageHeader';
import { Badge } from '../../components/ui/badge';
import { buttonVariants } from '../../components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '../../components/ui/card';
import { formatNumber } from '../../utils/format';

const TRAFFIC_HISTORY = [
  { month: 'Dec', organic: 82_000, paid: 1_300 },
  { month: 'Jan', organic: 88_000, paid: 1_500 },
  { month: 'Feb', organic: 85_000, paid: 1_450 },
  { month: 'Mar', organic: 96_000, paid: 1_700 },
  { month: 'Apr', organic: 103_000, paid: 1_650 },
  { month: 'May', organic: 99_000, paid: 1_900 },
  { month: 'Jun', organic: 112_000, paid: 2_000 },
  { month: 'Jul', organic: 108_000, paid: 1_850 },
  { month: 'Aug', organic: 119_000, paid: 2_150 },
  { month: 'Sep', organic: 123_000, paid: 2_000 },
  { month: 'Oct', organic: 117_000, paid: 2_250 },
  { month: 'Nov', organic: 128_400, paid: 2_300 },
];

const CITATION_HISTORY = [
  { month: 'Dec', chatgpt: 42, perplexity: 30, gemini: 21 },
  { month: 'Jan', chatgpt: 45, perplexity: 32, gemini: 22 },
  { month: 'Feb', chatgpt: 49, perplexity: 36, gemini: 25 },
  { month: 'Mar', chatgpt: 53, perplexity: 39, gemini: 29 },
  { month: 'Apr', chatgpt: 57, perplexity: 42, gemini: 31 },
  { month: 'May', chatgpt: 61, perplexity: 47, gemini: 35 },
  { month: 'Jun', chatgpt: 65, perplexity: 50, gemini: 38 },
  { month: 'Jul', chatgpt: 69, perplexity: 54, gemini: 41 },
  { month: 'Aug', chatgpt: 74, perplexity: 59, gemini: 43 },
  { month: 'Sep', chatgpt: 77, perplexity: 64, gemini: 46 },
  { month: 'Oct', chatgpt: 82, perplexity: 69, gemini: 49 },
  { month: 'Nov', chatgpt: 86, perplexity: 74, gemini: 51 },
];

const AI_ENGINES = [
  { name: 'ChatGPT', color: 'bg-emerald-500', mentions: 128, citedPages: 86 },
  { name: 'Perplexity', color: 'bg-sky-500', mentions: 96, citedPages: 74 },
  { name: 'Gemini', color: 'bg-blue-500', mentions: 72, citedPages: 51 },
];

export function DomainOverviewPage(): JSX.Element {
  const theme = useThemeColors();
  const organicColor = colorAt(theme, 0);
  const paidColor = colorAt(theme, 2);
  const chatgptColor = colorAt(theme, 0);
  const perplexityColor = colorAt(theme, 1);
  const geminiColor = colorAt(theme, 4);

  return (
    <div className="space-y-6">
      <PageHeader
        eyebrow="Domain analytics"
        title="Domain overview"
        description="A unified snapshot of search performance, authority and AI search citations."
        actions={
          <>
            <Badge variant="warning">
              <Sparkles aria-hidden="true" className="h-3.5 w-3.5" />
              Illustrative demo data
            </Badge>
            <Link to="/backlinks" className={buttonVariants({ variant: 'secondary', size: 'sm' })}>
              Provider metrics
              <ArrowUpRight aria-hidden="true" className="h-3.5 w-3.5" />
            </Link>
          </>
        }
      />

      <Card>
        <CardContent className="flex flex-col gap-4 py-4 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex min-w-0 items-center gap-3">
            <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-primary-bg text-primary">
              <Search aria-hidden="true" className="h-5 w-5" />
            </span>
            <div className="min-w-0">
              <p className="text-xs font-semibold uppercase tracking-[0.15em] text-muted">Analyzed domain</p>
              <p className="truncate text-lg font-semibold text-foreground">example.com</p>
            </div>
          </div>
          <p className="text-xs text-muted">Worldwide · Desktop · Last 12 months</p>
        </CardContent>
      </Card>

      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-5">
        <MetricTile label="Authority score" value="64" icon={Target} tone="primary" hint="out of 100" />
        <MetricTile label="Organic traffic" value="128.4K" icon={Search} tone="success" hint="estimated visits / month" />
        <MetricTile label="Paid traffic" value="2.3K" icon={CreditCard} hint="estimated visits / month" />
        <MetricTile label="Referring domains" value="8.6K" icon={Users} tone="primary" hint="linking websites" />
        <MetricTile label="Backlinks" value="142.7K" icon={Link2} hint="total inbound links" />
      </div>

      <Card>
        <CardHeader className="flex-row items-start justify-between gap-4 space-y-0">
          <div className="space-y-1">
            <CardTitle>AI search visibility</CardTitle>
            <p className="text-sm text-muted">Brand mentions and pages cited across answer engines.</p>
          </div>
          <Badge variant="neutral">
            <Bot aria-hidden="true" className="h-3.5 w-3.5" />
            Sample snapshot
          </Badge>
        </CardHeader>
        <CardContent>
          <div className="grid gap-3 md:grid-cols-3">
            {AI_ENGINES.map((engine) => (
              <div key={engine.name} className="rounded-xl border border-border bg-surface/70 p-4">
                <div className="flex items-center gap-2">
                  <span className={`h-2.5 w-2.5 rounded-full ${engine.color}`} aria-hidden="true" />
                  <h3 className="font-semibold text-foreground">{engine.name}</h3>
                </div>
                <div className="mt-4 grid grid-cols-2 gap-3">
                  <AiMetric label="Mentions" value={engine.mentions} />
                  <AiMetric label="Cited pages" value={engine.citedPages} />
                </div>
              </div>
            ))}
          </div>
          <p className="mt-3 text-xs text-muted">
            AI citation figures are illustrative and are not live provider measurements.
          </p>
        </CardContent>
      </Card>

      <div className="grid gap-4 xl:grid-cols-2">
        <ChartCard
          title="Organic Search Distribution"
          description="Illustrative monthly organic and paid search traffic."
          height={300}
        >
          <ResponsiveContainer width="100%" height="100%">
            <AreaChart data={TRAFFIC_HISTORY} margin={{ top: 8, right: 12, bottom: 0, left: 0 }}>
              <CartesianGrid strokeDasharray="3 3" stroke={theme.grid} vertical={false} />
              <XAxis dataKey="month" stroke={theme.axis} tick={{ fontSize: 11, fill: theme.axis }} tickLine={false} axisLine={false} />
              <YAxis
                stroke={theme.axis}
                tick={{ fontSize: 11, fill: theme.axis }}
                tickLine={false}
                axisLine={false}
                width={48}
                tickFormatter={(value: number) => `${formatNumber(Math.round(value / 1000))}K`}
              />
              <Tooltip
                contentStyle={theme.tooltipContentStyle}
                itemStyle={theme.tooltipItemStyle}
                labelStyle={theme.tooltipLabelStyle}
                formatter={(value, name) => [formatNumber(typeof value === 'number' ? value : Number(value)), name === 'organic' ? 'Organic traffic' : 'Paid traffic']}
              />
              <Legend />
              <Area
                type="monotone"
                dataKey="organic"
                name="Organic traffic"
                stroke={organicColor}
                fill={organicColor}
                fillOpacity={0.14}
                strokeWidth={2}
                isAnimationActive={false}
              />
              <Area
                type="monotone"
                dataKey="paid"
                name="Paid traffic"
                stroke={paidColor}
                fill={paidColor}
                fillOpacity={0.12}
                strokeWidth={2}
                isAnimationActive={false}
              />
            </AreaChart>
          </ResponsiveContainer>
        </ChartCard>

        <ChartCard
          title="Top Cited Sources"
          description="Illustrative cited-page counts by AI answer engine over time."
          height={300}
        >
          <ResponsiveContainer width="100%" height="100%">
            <AreaChart data={CITATION_HISTORY} margin={{ top: 8, right: 12, bottom: 0, left: 0 }}>
              <CartesianGrid strokeDasharray="3 3" stroke={theme.grid} vertical={false} />
              <XAxis dataKey="month" stroke={theme.axis} tick={{ fontSize: 11, fill: theme.axis }} tickLine={false} axisLine={false} />
              <YAxis
                stroke={theme.axis}
                tick={{ fontSize: 11, fill: theme.axis }}
                tickLine={false}
                axisLine={false}
                width={40}
              />
              <Tooltip
                contentStyle={theme.tooltipContentStyle}
                itemStyle={theme.tooltipItemStyle}
                labelStyle={theme.tooltipLabelStyle}
                formatter={(value, name) => [formatNumber(typeof value === 'number' ? value : Number(value)), name]}
              />
              <Legend />
              <Area
                type="monotone"
                dataKey="chatgpt"
                name="ChatGPT"
                stroke={chatgptColor}
                fill={chatgptColor}
                fillOpacity={0.1}
                strokeWidth={2}
                isAnimationActive={false}
              />
              <Area
                type="monotone"
                dataKey="perplexity"
                name="Perplexity"
                stroke={perplexityColor}
                fill={perplexityColor}
                fillOpacity={0.1}
                strokeWidth={2}
                isAnimationActive={false}
              />
              <Area
                type="monotone"
                dataKey="gemini"
                name="Gemini"
                stroke={geminiColor}
                fill={geminiColor}
                fillOpacity={0.1}
                strokeWidth={2}
                isAnimationActive={false}
              />
            </AreaChart>
          </ResponsiveContainer>
        </ChartCard>
      </div>

      <p className="flex items-center gap-2 text-xs text-muted">
        <BarChart3 aria-hidden="true" className="h-4 w-4 shrink-0" />
        All figures and chart points on this page are sample data for interface demonstration only.
      </p>
    </div>
  );
}

function AiMetric({ label, value }: { label: string; value: number }): JSX.Element {
  return (
    <div>
      <p className="text-xs text-muted">{label}</p>
      <p className="mt-1 text-xl font-bold tabular-nums text-foreground">{formatNumber(value)}</p>
    </div>
  );
}
