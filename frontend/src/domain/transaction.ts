import { z } from 'zod';
import { IbanSchema } from './iban';
import { PositiveMoneySchema } from './money';

/** Backend: com.securebank.core.model.TransactionStatus ile BİREBİR (bkz. contract.test.ts). */
export const TransactionStatusSchema = z.enum(['PENDING', 'COMPLETED', 'FAILED']);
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
});
export type Transaction = z.infer<typeof TransactionSchema>;

export const TransactionListSchema = z.array(TransactionSchema);
