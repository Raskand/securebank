/**
 * Piyasa biçimlendirme. Değerler string; Intl.NumberFormat string'i doğrudan biçimlendirir (ES2023), number'a çevirmeye
 * gerek yok. Türkçe yüzde gösterimi "%1,25" (işaret önde: "−%0,48").
 */
const cache = new Map<string, Intl.NumberFormat>();
function nf(options: Intl.NumberFormatOptions): Intl.NumberFormat {
  const key = JSON.stringify(options);
  let f = cache.get(key);
  if (!f) {
    f = new Intl.NumberFormat('tr-TR', options);
    cache.set(key, f);
  }
  return f;
}

/** Kurlar 4 hane (kur gösterim geleneği), diğerleri kendi hane sayısıyla en az 2. */
export function formatDecimal(value: string, fractionDigits?: number): string {
  const digits = fractionDigits ?? Math.max(2, value.split('.')[1]?.length ?? 0);
  return nf({ minimumFractionDigits: digits, maximumFractionDigits: digits }).format(
    value as `${number}`,
  );
}

export type Trend = 'up' | 'down' | 'flat';

export function trendOf(changePct: string): Trend {
  if (changePct.startsWith('-')) return 'down';
  return /^0(\.0+)?$/.test(changePct) ? 'flat' : 'up';
}

export function formatPercent(changePct: string): string {
  const trend = trendOf(changePct);
  const abs = changePct.replace(/^-/, '');
  const sign = trend === 'down' ? '−' : trend === 'up' ? '+' : '';
  return `${sign}%${nf({ minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(abs as `${number}`)}`;
}

/** "14820000000" → "14,8 Mr ₺" */
export function formatVolume(volume: string): string {
  return `${nf({ notation: 'compact', maximumFractionDigits: 1 }).format(volume as `${number}`)} ₺`;
}

export const TREND_CLASS: Record<Trend, string> = {
  up: 'text-emerald-700',
  down: 'text-red-700',
  flat: 'text-fg-muted',
};
