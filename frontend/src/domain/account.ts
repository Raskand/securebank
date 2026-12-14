import { z } from 'zod';
import { IbanSchema } from './iban';
import { CurrencySchema, MoneySchema } from './money';

/** Backend'deki AccountStatus enum'unun birebir karşılığı. */
export const AccountStatusSchema = z.enum(['ACTIVE', 'FROZEN', 'CLOSED']);
export type AccountStatus = z.infer<typeof AccountStatusSchema>;

/** Backend AccountResponse DTO'su (entity değil!). Şema = tek kaynak; tip şemadan türetilir. */
export const AccountSchema = z
  .object({
    id: z.uuid(),
    iban: IbanSchema,
    ownerName: z.string().min(1),
    currency: CurrencySchema,
    balance: MoneySchema,
    status: AccountStatusSchema,
  })
  // Hesabın para birimi ile bakiyenin para birimi aynı olmalı; değilse "USD hesabı ₺ gösteriyor" hatası olur.
  .refine((a) => a.currency === a.balance.currency, {
    error: 'Hesap ve bakiye para birimi uyuşmuyor',
    path: ['balance', 'currency'],
  });
export type Account = z.infer<typeof AccountSchema>;

export const AccountListSchema = z.array(AccountSchema);

/**
 * Para birimi bazında toplam bakiye. Toplamı BACKEND hesaplar (BigDecimal); önyüz sadece gösterir.
 * Farklı para birimleri asla birbirine eklenmez: her para birimi ayrı satır.
 */
export const AccountSummarySchema = z.object({
  currency: CurrencySchema,
  total: MoneySchema,
  accountCount: z.number().int().nonnegative(),
});
export type AccountSummary = z.infer<typeof AccountSummarySchema>;
export const AccountSummaryListSchema = z.array(AccountSummarySchema);

/**
 * Gün 8: hesap açma isteği. Backend: `record OpenAccountRequest(@NotNull Currency currency)` (Gün 9).
 * Sahibi istekten DEĞİL oturumdan gelir (Gün 13): istemci başkası adına hesap açamaz.
 */
export const OpenAccountRequestSchema = z.object({
  currency: CurrencySchema,
});
export type OpenAccountRequest = z.infer<typeof OpenAccountRequestSchema>;

/** Gün 12: günlük transfer limiti (backend `LimitsResponse`). `day`: Türkiye saatine göre bugün. */
export const AccountLimitsSchema = z.object({
  day: z.iso.date(),
  dailyLimit: MoneySchema,
  usedToday: MoneySchema,
  remainingToday: MoneySchema,
});
export type AccountLimits = z.infer<typeof AccountLimitsSchema>;

/** Gün 12: aylık özet (backend procedure'ü `sp_monthly_statement`). `month`: YYYY-MM. */
export const MonthlySummarySchema = z.object({
  iban: IbanSchema,
  month: z.string().regex(/^\d{4}-\d{2}$/),
  totalIncoming: MoneySchema,
  totalOutgoing: MoneySchema,
  transactionCount: z.number().int().nonnegative(),
});
export type MonthlySummary = z.infer<typeof MonthlySummarySchema>;
