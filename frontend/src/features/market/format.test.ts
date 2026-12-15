import { describe, expect, it } from 'vitest';
import {
  formatDecimal,
  formatPercent,
  formatShortDate,
  formatSigned,
  formatVolume,
  trendOf,
} from './format';

describe('piyasa biçimlendirme', () => {
  it.each([
    ['0.43', 'up', '+%0,43'],
    ['-0.48', 'down', '−%0,48'],
    ['0.00', 'flat', '%0,00'],
    ['12.50', 'up', '+%12,50'],
  ] as const)('%s → %s, %s', (pct, trend, text) => {
    expect(trendOf(pct)).toBe(trend);
    expect(formatPercent(pct)).toBe(text);
  });

  it('kur 4 hane, fiyat 2 hane, Türkçe ayraçlar; string doğrudan biçimlenir', () => {
    expect(formatDecimal('51.2315', 4)).toBe('51,2315');
    expect(formatDecimal('10845.32', 2)).toBe('10.845,32');
    expect(formatDecimal('0.1390', 4)).toBe('0,1390');
  });

  it('işaretli fark', () => {
    expect(formatSigned('0.0241', 4)).toBe('+0,0241');
    expect(formatSigned('-3.75', 2)).toBe('−3,75');
    expect(formatSigned('0.00', 2)).toBe('0,00');
  });

  it('hacim (lot) kısa gösterim, yoksa tire', () => {
    expect(formatVolume('31250000')).toMatch(/^31,3\s?Mn$/);
    expect(formatVolume(null)).toBe('—');
  });

  it('günlük tarih saat dilimine göre kaymaz', () => {
    expect(formatShortDate('2026-12-14')).toBe('14 Ara');
  });
});
