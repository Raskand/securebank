import { z } from 'zod';
import { IbanSchema } from './iban';
import { MoneySchema, PositiveMoneySchema } from './money';

/**
 * Transfer akışının durumu (önyüzün gördüğü iş akışı). Gün 17: backend 10.000 TL üstünde PENDING_OTP (202) üretir;
 * 3 hatalı kodda CANCELLED.
 */
export const TransferStatusSchema = z.enum(['PENDING_OTP', 'COMPLETED', 'FAILED', 'CANCELLED']);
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

/** Gün 17: kur, backend'de BigDecimal (8 hane) → string. Number'a çevrilmez. */
export const RateStringSchema = z
  .string()
  .regex(/^(0|[1-9]\d*)(\.\d{1,8})?$/, 'Geçersiz kur biçimi')
  .brand<'RateString'>();
export type RateString = z.infer<typeof RateStringSchema>;

export const CreateTransferRequestSchema = z
  .object({
    fromIban: IbanSchema,
    toIban: IbanSchema,
    amount: PositiveMoneySchema,
    description: z.string().max(140).optional(),
    /** Gün 17 fix: dövizli transferde kullanıcının önizlemede gördüğü kur; farklıysa backend 409 FX_RATE_CHANGED */
    expectedFxRate: RateStringSchema.optional(),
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
  /** Gün 17: döviz transferinde alıcıya geçen tutar ve kur (aynı para biriminde alan yok) */
  creditedAmount: MoneySchema.optional(),
  fxRate: RateStringSchema.optional(),
  /** Gün 17: PENDING_OTP'de kodun kalan süresi (sn) ve kalan deneme hakkı */
  otpExpiresInSeconds: z.number().int().nonnegative().optional(),
  otpRemainingAttempts: z.number().int().min(0).max(3).optional(),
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

/** Gün 17: SMS kodu, tam 6 rakam (backend: @Pattern("\\d{6}")). */
export const OtpCodeSchema = z.string().regex(/^\d{6}$/, 'Kod 6 haneli olmalı');
export type OtpCode = z.infer<typeof OtpCodeSchema>;

/** Gün 17: OTP kutularından gelen değer tam ve geçerli mi */
export const isCompleteOtp = (value: string): value is OtpCode =>
  OtpCodeSchema.safeParse(value).success;
