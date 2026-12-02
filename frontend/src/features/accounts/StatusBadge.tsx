import type { AccountStatus } from '../../domain/account';

/**
 * Okunur durum rozeti: açık zemin + koyu yazı + ince çerçeve + nokta.
 * (MUI Chip'in dolgun yeşil/turuncu zemininde beyaz küçük yazı kontrastı düşüktü.)
 * `satisfies Record<AccountStatus, ...>`: yeni bir durum eklenirse burası derlenmez.
 */
const STYLES = {
  ACTIVE: {
    label: 'Aktif',
    badge: 'bg-emerald-50 text-emerald-800 ring-emerald-600/25',
    dot: 'bg-emerald-500',
  },
  FROZEN: {
    label: 'Bloke',
    badge: 'bg-amber-50 text-amber-900 ring-amber-600/30',
    dot: 'bg-amber-500',
  },
  CLOSED: {
    label: 'Kapalı',
    badge: 'bg-slate-100 text-slate-700 ring-slate-500/25',
    dot: 'bg-slate-400',
  },
} as const satisfies Record<AccountStatus, { label: string; badge: string; dot: string }>;

export function StatusBadge({ status }: { status: AccountStatus }) {
  const s = STYLES[status];
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs leading-none font-semibold ring-1 ring-inset ${s.badge}`}
    >
      <span className={`size-1.5 rounded-full ${s.dot}`} aria-hidden />
      {s.label}
    </span>
  );
}
