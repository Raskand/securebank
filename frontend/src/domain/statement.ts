import { z } from 'zod';
import { IbanSchema } from './iban';
import { MoneySchema } from './money';
import { TransactionListSchema } from './transaction';

/** YYYY-MM-DD (gün bazında, iki uç dahil; gün Türkiye saatine göre hesaplanır: backend StatementService). */
export const IsoDateSchema = z.iso.date();

/**
 * Backend `StatementResponse` karşılığı. Toplamları ve en yüksek 5 işlemi BACKEND (veritabanı) hesaplar.
 * Gün 12: işlem listesi yok; hareketler sayfalı uç noktada (`TransactionPageSchema`).
 */
export const StatementSchema = z.object({
  iban: IbanSchema,
  from: IsoDateSchema,
  to: IsoDateSchema,
  totalIncoming: MoneySchema,
  totalOutgoing: MoneySchema,
  topTransactions: TransactionListSchema,
});
export type Statement = z.infer<typeof StatementSchema>;

export interface DateRange {
  from: string;
  to: string;
}
