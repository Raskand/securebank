import { DollarSign, Euro, TurkishLira, type LucideIcon } from 'lucide-react';
import type { Currency } from '../../domain/money';

const ICONS = {
  TRY: { icon: TurkishLira, tone: 'bg-primary/10 text-primary' },
  USD: { icon: DollarSign, tone: 'bg-emerald-500/10 text-emerald-700' },
  EUR: { icon: Euro, tone: 'bg-indigo-500/10 text-indigo-700' },
} as const satisfies Record<Currency, { icon: LucideIcon; tone: string }>;

export function CurrencyIcon({
  currency,
  size = 'md',
}: {
  currency: Currency;
  size?: 'sm' | 'md';
}) {
  const { icon: Icon, tone } = ICONS[currency];
  const box = size === 'sm' ? 'size-9 rounded-lg' : 'size-11 rounded-xl';
  return (
    <span className={`grid shrink-0 place-items-center ${box} ${tone}`} aria-hidden>
      <Icon size={size === 'sm' ? 18 : 22} strokeWidth={2} />
    </span>
  );
}
