import { STATUS, type Status, type Tone } from '../lib/status';

// Gün 20: koyu tema karşılıkları (dark: değişkeni <html class="dark"> ile, styles/index.css)
const TONE = {
  success: {
    badge:
      'bg-emerald-50 text-emerald-800 ring-emerald-600/25 dark:bg-emerald-950/60 dark:text-emerald-200 dark:ring-emerald-400/30',
    dot: 'bg-emerald-500',
  },
  warning: {
    badge:
      'bg-amber-50 text-amber-900 ring-amber-600/30 dark:bg-amber-950/60 dark:text-amber-200 dark:ring-amber-400/30',
    dot: 'bg-amber-500',
  },
  danger: {
    badge:
      'bg-red-50 text-red-800 ring-red-600/25 dark:bg-red-950/60 dark:text-red-200 dark:ring-red-400/30',
    dot: 'bg-red-500',
  },
  neutral: {
    badge:
      'bg-slate-100 text-slate-700 ring-slate-500/25 dark:bg-slate-800 dark:text-slate-200 dark:ring-slate-400/30',
    dot: 'bg-slate-400',
  },
} as const satisfies Record<Tone, { badge: string; dot: string }>;

export function StatusChip({ status }: { status: Status }) {
  const { label, tone } = STATUS[status];
  const t = TONE[tone];
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs leading-none font-semibold whitespace-nowrap ring-1 ring-inset ${t.badge}`}
    >
      <span className={`size-1.5 rounded-full ${t.dot}`} aria-hidden />
      {label}
    </span>
  );
}
