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
  .regex(/^-?\d+(\.\d{1,2})?$/, 'Geçersiz tutar biçimi')
  .brand<'DecimalString'>();
export type DecimalString = z.infer<typeof DecimalStringSchema>;

export const MoneySchema = z.object({
  amount: DecimalStringSchema,
  currency: CurrencySchema,
});
export type Money = z.infer<typeof MoneySchema>;

/**
 * Intl.NumberFormat string kabul eder (ES2023 "Intl.NumberFormat v3"): string ondalık
 * sayıya çevrilmeden, hassasiyet kaybı olmadan biçimlenir.
 */
export function formatMoney(money: Money, locale = 'tr-TR'): string {
  return new Intl.NumberFormat(locale, { style: 'currency', currency: money.currency }).format(
    money.amount as `${number}`,
  );
}
