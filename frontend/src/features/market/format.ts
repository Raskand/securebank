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

/** Kurlar 4 hane (kur gösterim geleneği), fiyatlar 2. */
export function formatDecimal(value: string, fractionDigits: number): string {
  return nf({
    minimumFractionDigits: fractionDigits,
    maximumFractionDigits: fractionDigits,
  }).format(value as `${number}`);
}

export type Trend = 'up' | 'down' | 'flat';

/** İşaret string'ten okunur: "-0.48" düşüş, "0.00" sabit. */
export function trendOf(signed: string): Trend {
  if (signed.startsWith('-')) return 'down';
  return /^0(\.0+)?$/.test(signed) ? 'flat' : 'up';
}

const SIGN: Record<Trend, string> = { up: '+', down: '−', flat: '' };

export function formatPercent(changePct: string): string {
  const abs = changePct.replace(/^-/, '');
  return `${SIGN[trendOf(changePct)]}%${formatDecimal(abs, 2)}`;
}

/** İşaretli fark: "0.0241" → "+0,0241", "-3.75" → "−3,75" (gerçek eksi işareti, ekran okuyucu "eksi" okur). */
export function formatSigned(change: string, fractionDigits: number): string {
  return `${SIGN[trendOf(change)]}${formatDecimal(change.replace(/^-/, ''), fractionDigits)}`;
}

/** Lot adedi, kısa: "31250000" → "31,3 Mn" */
export function formatVolume(volume: string | null): string {
  return volume === null
    ? '—'
    : nf({ notation: 'compact', maximumFractionDigits: 1 }).format(volume as `${number}`);
}

const shortDate = new Intl.DateTimeFormat('tr-TR', {
  day: 'numeric',
  month: 'short',
  timeZone: 'UTC',
});
const longDate = new Intl.DateTimeFormat('tr-TR', { dateStyle: 'long', timeZone: 'UTC' });
const dateTime = new Intl.DateTimeFormat('tr-TR', {
  dateStyle: 'medium',
  timeStyle: 'short',
  timeZone: 'Europe/Istanbul',
});

/** "2026-12-14" → "14 Ara" (tarih günlük; saat dilimi kaymasın diye UTC gece yarısı olarak yorumlanır) */
export const formatShortDate = (isoDate: string) =>
  shortDate.format(new Date(`${isoDate}T00:00:00Z`));
export const formatLongDate = (isoDate: string) =>
  longDate.format(new Date(`${isoDate}T00:00:00Z`));
/** Zaman damgası, İstanbul saatiyle: "15 Ara 2026 14:05" */
export const formatDateTime = (iso: string) => dateTime.format(new Date(iso));

export const TREND_CLASS: Record<Trend, string> = {
  up: 'text-emerald-700',
  down: 'text-red-700',
  flat: 'text-fg-muted',
};

export const TREND_STROKE: Record<Trend, string> = {
  up: '#047857',
  down: '#b91c1c',
  flat: '#64748b',
};
