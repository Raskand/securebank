import { z } from 'zod';
import { CurrencySchema, MoneySchema } from './money';
import { RateStringSchema } from './transfer';

/**
 * Gün 17: GET /api/fx/quote yanıtı. Kur ve karşı tutar backend'de hesaplanır (BigDecimal, HALF_EVEN): önyüz
 * kurla çarpma YAPMAZ, sadece gösterir. Böylece önizlemedeki tutar transferde yatacak tutarla birebir aynı.
 */
export const FxQuoteSchema = z.object({
  from: CurrencySchema,
  to: CurrencySchema,
  rate: RateStringSchema,
  rateDate: z.iso.date(),
  amount: MoneySchema.optional(),
  converted: MoneySchema.optional(),
});
export type FxQuote = z.infer<typeof FxQuoteSchema>;
