import type { Money } from '../../domain/money';
import { formatMoney } from '../../domain/money';

type Direction = 'incoming' | 'outgoing';

type Props = {
  money: Money;
  /** Hareket yönü: gelen yeşil "+", giden kırmızı "−". Verilmezse işaretsiz ve renksiz. */
  direction?: Direction;
  className?: string;
  'data-testid'?: string;
};

const DIRECTION = {
  incoming: { sign: '+', color: 'text-emerald-700', label: 'Gelen' },
  outgoing: { sign: '−', color: 'text-red-700', label: 'Giden' },
} as const satisfies Record<Direction, { sign: string; color: string; label: string }>;

/**
 * Para gösteriminin TEK yolu (Gün 7 refactor: 13 yerde `formatMoney` + elle işaret/renk vardı).
 * - Tutar string olarak gelir, `formatMoney` (Intl.NumberFormat) biçimler: number aritmetiği yok.
 * - İşaret METİN olarak eklenir; tutar negatife çevrilmez.
 * - `tabular-nums`: rakamlar eşit genişlikte, sütunlarda alt alta hizalı.
 * - Yön varsa ekran okuyucuya "Gelen ₺85.000,00" okunur (renk tek başına anlam taşımaz).
 */
export function MoneyText({ money, direction, className = '', 'data-testid': testId }: Props) {
  const text = formatMoney(money);
  if (!direction) {
    return (
      <span className={`tabular-nums ${className}`} data-testid={testId}>
        {text}
      </span>
    );
  }
  const d = DIRECTION[direction];
  return (
    <span
      className={`tabular-nums ${d.color} ${className}`}
      aria-label={`${d.label} ${text}`}
      data-testid={testId}
    >
      {d.sign}
      {text}
    </span>
  );
}
