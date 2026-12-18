import { z } from 'zod';
import { IbanSchema } from './iban';
import { PositiveMoneySchema } from './money';

/** Backend: com.securebank.core.model.TransactionStatus ile BİREBİR (bkz. contract.test.ts). */
// Gün 17: PENDING_OTP (10.000 TL üstü, SMS kodu bekleniyor) ve CANCELLED (3 hatalı kod)
export const TransactionStatusSchema = z.enum([
  'PENDING',
  'PENDING_OTP',
  'COMPLETED',
  'FAILED',
  'CANCELLED',
]);
export type TransactionStatus = z.infer<typeof TransactionStatusSchema>;

/** Backend Transaction record'unun JSON karşılığı. Tutar her zaman pozitif; yönü IBAN'lar belirler. */
export const TransactionSchema = z.object({
  id: z.uuid(),
  fromIban: IbanSchema,
  toIban: IbanSchema,
  amount: PositiveMoneySchema,
  status: TransactionStatusSchema,
  createdAt: z.iso.datetime({ offset: true }),
  description: z.string().optional(),
  /** Gün 17: döviz transferinde alıcıya geçen tutar (alıcı hesabın para biriminde) */
  creditedAmount: PositiveMoneySchema.optional(),
  fxRate: z.string().optional(),
});
export type Transaction = z.infer<typeof TransactionSchema>;

/** Gün 17: hesabın gördüğü tutar: alıcıysa (dövizli işlemde) karşı tutar, gönderense gönderilen. */
export function amountFor(tx: Transaction, iban: string) {
  return tx.toIban === iban && tx.creditedAmount ? tx.creditedAmount : tx.amount;
}

export const TransactionListSchema = z.array(TransactionSchema);

/**
 * Gün 11: sayfalı hareketler. Backend `PageResponse<TransactionResponse>` (Spring Data `Page`'in kendi JSON'u değil:
 * o kararlı bir sözleşme değil).
 */
export const TransactionPageSchema = z.object({
  content: TransactionListSchema,
  page: z.number().int().nonnegative(),
  size: z.number().int().positive(),
  totalElements: z.number().int().nonnegative(),
  totalPages: z.number().int().nonnegative(),
});
export type TransactionPage = z.infer<typeof TransactionPageSchema>;

/** Backend'in beyaz listesindeki sıralanabilir alanlar (`AccountController.SORTABLE`). */
export const TransactionSortFieldSchema = z.enum(['createdAt', 'amount', 'status', 'description']);
export type TransactionSortField = z.infer<typeof TransactionSortFieldSchema>;

export interface TransactionPageQuery {
  /** YYYY-MM-DD, iki uç dahil (isteğe bağlı) */
  from?: string | undefined;
  to?: string | undefined;
  /** 0'dan başlar */
  page: number;
  /** En fazla 100 */
  size: number;
  sort: { field: TransactionSortField; direction: 'asc' | 'desc' };
}
