import { z } from 'zod';

/**
 * Piyasa verisi sözleşmesi (ui-refactors-2). Backend karşılığı: `api/market/FxBoardResponse`, `StockBoardResponse`.
 * Kur, fiyat ve yüzdeler `number` değil ondalık STRING: backend'in BigDecimal'ı birebir taşınır, önyüz aritmetik
 * yapmaz (değişim ve yüzdeyi backend hesaplar), sadece biçimlendirir.
 */
const DecimalSchema = z.string().regex(/^-?(0|[1-9]\d*)\.\d{2,8}$/, 'Geçersiz ondalık');
const PercentSchema = z.string().regex(/^-?(0|[1-9]\d*)\.\d{2}$/, 'Geçersiz yüzde');
const CurrencyCodeSchema = z.string().regex(/^[A-Z]{3}$/);

export const FxPointSchema = z.object({ date: z.iso.date(), rate: DecimalSchema });

export const FxPairSchema = z.object({
  base: CurrencyCodeSchema,
  quote: CurrencyCodeSchema,
  /** 1 base = rate quote, 4 hane. Ör. USD/TRY "51.2315" */
  rate: DecimalSchema,
  /** Bir önceki yayın gününe göre fark */
  change: DecimalSchema,
  changePct: PercentSchema,
  /** Kurun geçerli olduğu gün (ECB yayın günü) */
  rateDate: z.iso.date(),
  /** Eskiden yeniye; son eleman = rate */
  history: z.array(FxPointSchema),
});
export type FxPair = z.infer<typeof FxPairSchema>;

export const FxBoardSchema = z.object({
  source: z.string(),
  /** Son BAŞARILI toplama. Hiç toplanmadıysa null */
  updatedAt: z.iso.datetime({ offset: true }).nullable(),
  /** Son başarılı toplama çok eski: ekranda uyarı */
  stale: z.boolean(),
  pairs: z.array(FxPairSchema),
});
export type FxBoard = z.infer<typeof FxBoardSchema>;

export const StockSchema = z.object({
  symbol: z.string().min(1),
  name: z.string().min(1),
  currency: CurrencyCodeSchema,
  price: DecimalSchema,
  change: DecimalSchema,
  changePct: PercentSchema,
  /** Günlük işlem adedi (lot), tam sayı string. Kaynak vermediyse null */
  volume: z.string().regex(/^\d+$/).nullable(),
  marketTime: z.iso.datetime({ offset: true }),
  /** Son ~30 günün kapanışları, eskiden yeniye */
  history: z.array(DecimalSchema),
});
export type Stock = z.infer<typeof StockSchema>;

export const StockBoardSchema = z.object({
  index: z.string(),
  source: z.string(),
  updatedAt: z.iso.datetime({ offset: true }).nullable(),
  stale: z.boolean(),
  stocks: z.array(StockSchema),
});
export type StockBoard = z.infer<typeof StockBoardSchema>;

export const pairLabel = (p: Pick<FxPair, 'base' | 'quote'>) => `${p.base}/${p.quote}`;
