import type { Config } from 'tailwindcss';

/**
 * Token-backed colours use `rgb(var(--*-rgb) / <alpha-value>)` so Tailwind's
 * opacity modifiers work for both themes (for example `bg-primary/15`).
 */
const token = (variable: string) => `rgb(var(${variable}) / <alpha-value>)`;

export default {
  darkMode: 'class',
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        jasper: {
          obsidian: '#090A0F',
          surface: '#12131C',
          elevated: '#191B28',
          purple: '#8B5CF6',
          indigo: '#6366F1',
          emerald: '#10B981',
          titanium: '#26283B',
          white: '#F8FAFC',
          muted: '#94A3B8',
        },
        background: token('--background-rgb'),
        card: token('--card-rgb'),
        surface: {
          DEFAULT: token('--surface-rgb'),
          elevated: token('--surface-elevated-rgb'),
        },
        foreground: token('--text-rgb'),
        muted: token('--text-secondary-rgb'),
        border: token('--border-rgb'),
        primary: {
          DEFAULT: token('--primary-rgb'),
          hover: token('--primary-hover-rgb'),
          foreground: token('--primary-foreground-rgb'),
          bg: 'var(--primary-bg)',
        },
        success: {
          DEFAULT: token('--success-rgb'),
          bg: 'var(--success-bg)',
        },
        warning: {
          DEFAULT: token('--warning-rgb'),
          bg: 'var(--warning-bg)',
        },
        danger: {
          DEFAULT: token('--error-rgb'),
          foreground: token('--error-fg-rgb'),
          bg: 'var(--error-bg)',
        },
        info: {
          DEFAULT: token('--info-rgb'),
          bg: 'var(--info-bg)',
        },
        sidebar: {
          DEFAULT: token('--sidebar-rgb'),
          card: token('--sidebar-card-rgb'),
          text: token('--sidebar-text-rgb'),
          muted: token('--sidebar-muted-rgb'),
          border: token('--sidebar-border-rgb'),
        },
        brand: {
          purple: token('--brand-purple-rgb'),
          indigo: token('--brand-indigo-rgb'),
          blue: token('--brand-blue-rgb'),
          green: token('--brand-green-rgb'),
          emerald: token('--brand-emerald-rgb'),
          navy: token('--brand-navy-rgb'),
          obsidian: token('--brand-obsidian-rgb'),
        },
        chart1: 'var(--chart-1)',
        chart2: 'var(--chart-2)',
        chart3: 'var(--chart-3)',
        chart4: 'var(--chart-4)',
        chart5: 'var(--chart-5)',
      },
      borderColor: {
        DEFAULT: token('--border-rgb'),
      },
      borderRadius: {
        DEFAULT: 'var(--radius)',
        lg: 'var(--radius-lg)',
        '2xl': '1.25rem',
        '3xl': 'var(--radius-3xl)',
      },
      fontFamily: {
        sans: [
          'Inter',
          'Avenir Next',
          'ui-sans-serif',
          'system-ui',
          '-apple-system',
          'Segoe UI',
          'Roboto',
          'Helvetica Neue',
          'Arial',
          'sans-serif',
        ],
      },
      backgroundImage: {
        'brand-gradient': 'var(--brand-gradient)',
        'brand-gradient-hover': 'var(--brand-gradient-hover)',
        'glass-sheen':
          'linear-gradient(155deg, rgb(var(--primary-rgb) / 0.06) 0%, transparent 38%, rgb(var(--primary-rgb) / 0.025) 100%)',
      },
      boxShadow: {
        sm: 'var(--shadow-sm)',
        card: 'var(--shadow-card)',
        glow: 'var(--shadow-glow)',
        glass: '0 1px 0 rgb(255 255 255 / 0.04) inset, 0 18px 42px -26px rgb(0 0 0 / 0.85), 0 0 0 1px rgb(139 92 246 / 0.08)',
        'glass-hover': '0 0 0 1px rgb(139 92 246 / 0.22), 0 16px 42px -22px rgb(99 102 241 / 0.42)',
      },
      transitionTimingFunction: {
        spring: 'cubic-bezier(0.16, 1, 0.3, 1)',
      },
      keyframes: {
        'fade-up': {
          '0%': { opacity: '0', transform: 'translateY(12px)' },
          '100%': { opacity: '1', transform: 'translateY(0)' },
        },
        'soft-pulse': {
          '0%, 100%': { opacity: '0.55' },
          '50%': { opacity: '1' },
        },
        'pulse-glow': {
          '0%, 100%': { boxShadow: '0 0 0 1px rgb(var(--primary-rgb) / 0.12), 0 0 28px -14px rgb(var(--primary-rgb) / 0.3)' },
          '50%': { boxShadow: '0 0 0 1px rgb(var(--primary-rgb) / 0.2), 0 0 42px -12px rgb(var(--primary-rgb) / 0.42)' },
        },
        shimmer: {
          '0%': { backgroundPosition: '-200% 0' },
          '100%': { backgroundPosition: '200% 0' },
        },
        float: {
          '0%, 100%': { transform: 'translateY(0)' },
          '50%': { transform: 'translateY(-4px)' },
        },
        'scan-line': {
          '0%': { transform: 'translateY(-10%)', opacity: '0' },
          '20%': { opacity: '1' },
          '80%': { opacity: '1' },
          '100%': { transform: 'translateY(460%)', opacity: '0' },
        },
      },
      animation: {
        'fade-up': 'fade-up 560ms cubic-bezier(0.16, 1, 0.3, 1) both',
        'soft-pulse': 'soft-pulse 2.8s ease-in-out infinite',
        'pulse-glow': 'pulse-glow 3.4s ease-in-out infinite',
        shimmer: 'shimmer 2.8s linear infinite',
        float: 'float 4s ease-in-out infinite',
        'scan-line': 'scan-line 2.6s ease-in-out infinite',
      },
    },
  },
  plugins: [],
} satisfies Config;
