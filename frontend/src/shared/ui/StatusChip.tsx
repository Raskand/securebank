import { STATUS, type Status, type Tone } from '../lib/status';

const TONE = {
  success: { badge: 'bg-emerald-50 text-emerald-800 ring-emerald-600/25', dot: 'bg-emerald-500' },
  warning: { badge: 'bg-amber-50 text-amber-900 ring-amber-600/30', dot: 'bg-amber-500' },
  danger: { badge: 'bg-red-50 text-red-800 ring-red-600/25', dot: 'bg-red-500' },
  neutral: { badge: 'bg-slate-100 text-slate-700 ring-slate-500/25', dot: 'bg-slate-400' },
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
