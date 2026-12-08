import { z } from 'zod';

/**
 * Piyasa verisi sözleşmesi. Kur ve fiyatlar `number` değil ondalık STRING: para gibi kesinlik kaybı olmasın ve backend'in
 * BigDecimal'ı birebir taşınsın. Para birimi burada geniş (CNY dahil): bu bir hesap para birimi değil, kotasyon.
 */
const DecimalSchema = z.string().regex(/^(0|[1-9]\d*)\.\d{2,6}$/, 'Geçersiz ondalık');
const PercentSchema = z.string().regex(/^-?(0|[1-9]\d*)\.\d{2}$/, 'Geçersiz yüzde');
const CurrencyCodeSchema = z.string().regex(/^[A-Z]{3}$/);

export const FxQuoteSchema = z.object({
  base: CurrencyCodeSchema,
  quote: CurrencyCodeSchema,
  /** 1 base = rate quote. Ör. USD/TRY 42.8512 */
  rate: DecimalSchema,
  /** Son 24 saatteki değişim, yüzde (backend hesaplar). */
  changePct: PercentSchema,
  /** Son 24 saat, eşit aralıklı, eskiden yeniye; son eleman = rate. Sadece grafik için. */
  history: z.array(DecimalSchema).min(2),
});
export type FxQuote = z.infer<typeof FxQuoteSchema>;

export const InstrumentKindSchema = z.enum(['INDEX', 'COMMODITY', 'CRYPTO']);
export type InstrumentKind = z.infer<typeof InstrumentKindSchema>;

export const InstrumentSchema = z.object({
  symbol: z.string().min(1),
  name: z.string().min(1),
  kind: InstrumentKindSchema,
  /** "puan", "TRY", "USD" */
  unit: z.string().min(1),
  last: DecimalSchema,
  changePct: PercentSchema,
});
export type Instrument = z.infer<typeof InstrumentSchema>;

export const StockSchema = z.object({
  symbol: z.string().min(1),
  name: z.string().min(1),
  /** Son fiyat, TRY */
  last: DecimalSchema,
  changePct: PercentSchema,
  /** Günlük işlem hacmi, TRY, tam sayı string (milyarlar: number'da kesinlik sınırına yaklaşmasın) */
  volume: z.string().regex(/^\d+$/),
});
export type Stock = z.infer<typeof StockSchema>;

export const MarketOverviewSchema = z.object({
  asOf: z.iso.datetime({ offset: true }),
  fx: z.array(FxQuoteSchema),
  instruments: z.array(InstrumentSchema),
  /** En çok işlem gören hisseler (hacme göre, backend sıralar) */
  mostActive: z.array(StockSchema),
});
export type MarketOverview = z.infer<typeof MarketOverviewSchema>;

export const pairLabel = (q: Pick<FxQuote, 'base' | 'quote'>) => `${q.base}/${q.quote}`;
