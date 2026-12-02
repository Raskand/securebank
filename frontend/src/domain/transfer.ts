import { z } from 'zod';
import { IbanSchema } from './iban';
import { MoneySchema, PositiveMoneySchema } from './money';

export const TransferStatusSchema = z.enum(['PENDING_OTP', 'COMPLETED', 'FAILED']);
export type TransferStatus = z.infer<typeof TransferStatusSchema>;

export const CreateTransferRequestSchema = z
  .object({
    fromIban: IbanSchema,
    toIban: IbanSchema,
    amount: PositiveMoneySchema,
    description: z.string().max(140).optional(),
  })
  .refine((r) => r.fromIban !== r.toIban, {
    error: 'Gönderen ve alıcı hesap aynı olamaz',
    path: ['toIban'],
  });
export type CreateTransferRequest = z.infer<typeof CreateTransferRequestSchema>;

export const TransferSchema = z.object({
  id: z.uuid(),
  fromIban: IbanSchema,
  toIban: IbanSchema,
  amount: MoneySchema,
  status: TransferStatusSchema,
  createdAt: z.iso.datetime({ offset: true }),
});
export type Transfer = z.infer<typeof TransferSchema>;
