import { useSearchParams } from 'react-router';
import type { DateRange } from '../../domain/statement';

const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/;

/** YYYY-MM-DD, Türkiye saatine göre bugün. */
function todayInIstanbul(): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Istanbul' }).format(new Date());
}

/** Takvim günü çıkarma (para değil, tarih aritmetiği). UTC öğlen kullanılır: yaz saati geçişi gün kaydırmasın. */
function minusDays(isoDate: string, days: number): string {
  const d = new Date(`${isoDate}T12:00:00Z`);
  d.setUTCDate(d.getUTCDate() - days);
  return d.toISOString().slice(0, 10);
}

/**
 * Tarih filtresi URL query param'ında (`?from=2026-11-01&to=2026-11-30`): link paylaşılabilir, sayfa yenilenince
 * filtre kalır, geri tuşu önceki filtreye döner. Varsayılan: son 30 gün.
 */
export function useDateRange() {
  const [params, setParams] = useSearchParams();
  const to = params.get('to') ?? todayInIstanbul();
  const from = params.get('from') ?? minusDays(to, 30);
  const range: DateRange = { from, to };

  const error =
    !ISO_DATE.test(from) || !ISO_DATE.test(to)
      ? 'Tarih biçimi YYYY-MM-DD olmalı'
      : from > to
        ? 'Başlangıç tarihi bitişten sonra olamaz'
        : null;

  const setRange = (next: Partial<DateRange>) => {
    setParams(
      (prev) => {
        const p = new URLSearchParams(prev);
        if (next.from !== undefined) p.set('from', next.from);
        if (next.to !== undefined) p.set('to', next.to);
        if (!p.has('from')) p.set('from', from);
        if (!p.has('to')) p.set('to', to);
        return p;
      },
      { replace: true },
    );
  };

  return { range, error, setRange };
}
