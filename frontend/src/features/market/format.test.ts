import { describe, expect, it } from 'vitest';
import { formatDecimal, formatPercent, formatVolume, trendOf } from './format';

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

  it('kur 4 hane, Türkçe ayraçlar; string doğrudan biçimlenir (number kesinliği yok)', () => {
    expect(formatDecimal('42.8512', 4)).toBe('42,8512');
    expect(formatDecimal('10845.32', 2)).toBe('10.845,32');
    expect(formatDecimal('0.1662', 4)).toBe('0,1662');
  });

  it('hacim kısa gösterim', () => {
    expect(formatVolume('14820000000')).toMatch(/^14,8\s?Mr ₺$/);
  });
});
