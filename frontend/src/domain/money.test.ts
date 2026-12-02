import { describe, expect, it } from 'vitest';
import { formatMoney, MoneySchema, PositiveMoneySchema } from './money';

describe('Money', () => {
  it('string tutarı number’a çevirmeden Türkçe biçimler', () => {
    const money = MoneySchema.parse({ amount: '1234567.89', currency: 'TRY' });
    expect(formatMoney(money)).toBe('₺1.234.567,89');
  });

  it('kayan nokta hatası olmadan büyük tutarı korur', () => {
    const money = MoneySchema.parse({ amount: '9007199254740993.10', currency: 'TRY' });
    expect(formatMoney(money)).toBe('₺9.007.199.254.740.993,10');
  });

  it('baştaki sıfırı reddeder, tek sıfırı kabul eder', () => {
    expect(MoneySchema.safeParse({ amount: '007.50', currency: 'TRY' }).success).toBe(false);
    expect(MoneySchema.safeParse({ amount: '0.50', currency: 'TRY' }).success).toBe(true);
  });

  it('number tutarı ve 3 ondalık haneyi reddeder', () => {
    expect(MoneySchema.safeParse({ amount: 10, currency: 'TRY' }).success).toBe(false);
    expect(MoneySchema.safeParse({ amount: '10.123', currency: 'TRY' }).success).toBe(false);
  });
});

describe('PositiveMoneySchema (işlem tutarı)', () => {
  it.each(['0', '0.00', '-50.00'])('%s reddedilir', (amount) => {
    expect(PositiveMoneySchema.safeParse({ amount, currency: 'TRY' }).success).toBe(false);
  });

  it('0.01 kabul edilir', () => {
    expect(PositiveMoneySchema.safeParse({ amount: '0.01', currency: 'TRY' }).success).toBe(true);
  });
});
