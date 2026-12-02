import { z } from 'zod';

export const CurrencySchema = z.enum(['TRY', 'USD', 'EUR']);
export type Currency = z.infer<typeof CurrencySchema>;

/**
 * Tutar backend'den STRING gelir (Java BigDecimal → JSON string). Asla number'a çevrilip
 * aritmetik yapılmaz: 0.1 + 0.2 !== 0.3 sorunu JS'te de Java'daki double ile aynıdır.
 * `brand` sayesinde sıradan bir string, doğrulanmadan DecimalString yerine kullanılamaz.
 */
export const DecimalStringSchema = z
  .string()
  .regex(/^-?(0|[1-9]\d*)(\.\d{1,2})?$/, 'Geçersiz tutar biçimi') // baştaki sıfır yok: '007.50' geçersiz
  .brand<'DecimalString'>();
export type DecimalString = z.infer<typeof DecimalStringSchema>;

export const MoneySchema = z.object({
  amount: DecimalStringSchema,
  currency: CurrencySchema,
});
export type Money = z.infer<typeof MoneySchema>;

/**
 * İşlem tutarı (transfer, para yatırma): bakiye negatif olabilir ama işlem tutarı sıfırdan BÜYÜK olmalı.
 * Aynı kural backend'de @Positive ile tekrar edilir; önyüzdeki kontrol sadece kullanıcı deneyimi içindir.
 */
export const PositiveMoneySchema = MoneySchema.refine((m) => !m.amount.startsWith('-'), {
  error: 'Tutar negatif olamaz',
  path: ['amount'],
}).refine((m) => !/^0+(\.0+)?$/.test(m.amount), {
  error: 'Tutar sıfırdan büyük olmalı',
  path: ['amount'],
});

/**
 * Intl.NumberFormat string kabul eder (ES2023 "Intl.NumberFormat v3"): string ondalık
 * sayıya çevrilmeden, hassasiyet kaybı olmadan biçimlenir.
 */
export function formatMoney(money: Money, locale = 'tr-TR'): string {
  return new Intl.NumberFormat(locale, { style: 'currency', currency: money.currency }).format(
    money.amount as `${number}`,
  );
}
