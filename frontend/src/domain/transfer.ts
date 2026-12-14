import { z } from 'zod';
import { IbanSchema } from './iban';
import { MoneySchema, PositiveMoneySchema } from './money';

/**
 * Transfer akışının durumu (önyüzün gördüğü iş akışı).
 * Not: backend'de Gün 2 itibarıyla sadece COMPLETED/FAILED var; PENDING_OTP Gün 17'de (Redis OTP) eklenecek.
 * Önyüz bu durumu bugünden tanıyor ki Gün 5'teki OTP yönlendirmesi hazır olsun (MSW şimdiden üretiyor).
 */
export const TransferStatusSchema = z.enum(['PENDING_OTP', 'COMPLETED', 'FAILED']);
export type TransferStatus = z.infer<typeof TransferStatusSchema>;

/** Backend: com.securebank.core.transfer.FailureReason ile BİREBİR (bkz. contract.test.ts). */
export const FailureReasonSchema = z.enum([
  'SAME_ACCOUNT',
  'CURRENCY_MISMATCH',
  'INSUFFICIENT_BALANCE',
  'ACCOUNT_NOT_ACTIVE',
  'INVALID_AMOUNT',
  // Gün 12
  'DAILY_LIMIT_EXCEEDED',
]);
export type FailureReason = z.infer<typeof FailureReasonSchema>;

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

/**
 * Backend'deki `sealed interface TransferResult permits Success, Failed`'in TS karşılığı:
 * discriminated union. `outcome` alanına göre TS hangi dalda olduğunu bilir; switch'te eksik dal derleme hatasıdır.
 */
export const TransferResultSchema = z.discriminatedUnion('outcome', [
  z.object({ outcome: z.literal('SUCCESS'), transfer: TransferSchema }),
  z.object({ outcome: z.literal('FAILED'), reason: FailureReasonSchema, message: z.string() }),
]);
export type TransferResult = z.infer<typeof TransferResultSchema>;
