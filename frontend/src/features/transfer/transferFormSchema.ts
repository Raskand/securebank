import { z } from 'zod';
import type { Account } from '../../domain/account';
import type { Money } from '../../domain/money';
import { parseUserAmount, toMinorUnits } from '../../domain/decimal';
import { CreateTransferRequestSchema, type CreateTransferRequest } from '../../domain/transfer';

/** Formun ham alanları (input'lar string). API isteğine `toTransferRequest` ile dönüşür. */
export type TransferFormValues = {
  fromIban: string;
  toIban: string;
  amount: string;
  description: string;
};

/** TR IBAN: TR + 24 hane. (Genel IbanSchema tüm ülkeleri kabul eder; transfer formu sadece yurt içi.) */
const TR_IBAN = /^TR\d{24}$/;

/**
 * Şema kullanıcının hesaplarına bağlı: "tutar ≤ bakiye" ve "bloke hesap seçilemez" kuralları için hesap listesi gerekir.
 * Bu kurallar KULLANICI DENEYİMİ içindir; asıl kontrol backend'de (bakiye bu arada değişebilir, istemci atlatılabilir).
 */
export function buildTransferFormSchema(accounts: readonly Account[]) {
  return z
    .object({
      fromIban: z.string().min(1, 'Gönderen hesabı seç'),
      toIban: z
        .string()
        .transform((v) => v.replace(/\s+/g, '').toUpperCase())
        .refine((v) => v.length > 0, 'Alıcı IBAN zorunlu')
        .refine((v) => v.length === 0 || TR_IBAN.test(v), 'Geçerli bir TR IBAN gir (TR + 24 hane)'),
      amount: z.string().refine((v) => v.trim() !== '', 'Tutar zorunlu'),
      description: z.string().max(140, 'Açıklama en fazla 140 karakter'),
    })
    .superRefine((values, ctx) => {
      const from = accounts.find((a) => a.iban === values.fromIban);
      if (!from) {
        ctx.addIssue({ code: 'custom', path: ['fromIban'], message: 'Gönderen hesabı seç' });
        return;
      }
      if (from.status !== 'ACTIVE') {
        ctx.addIssue({
          code: 'custom',
          path: ['fromIban'],
          message: 'Bloke ya da kapalı hesaptan transfer yapılamaz',
        });
      }
      if (values.toIban === from.iban) {
        ctx.addIssue({
          code: 'custom',
          path: ['toIban'],
          message: 'Gönderen ve alıcı hesap aynı olamaz',
        });
      }

      if (values.amount.trim() === '') return;
      const amount = parseUserAmount(values.amount);
      const minor = amount === null ? null : toMinorUnits(amount);
      if (minor === null) {
        ctx.addIssue({
          code: 'custom',
          path: ['amount'],
          message: 'Tutarı 1250,50 biçiminde gir (en fazla 2 kuruş hanesi)',
        });
        return;
      }
      if (minor <= 0n) {
        ctx.addIssue({ code: 'custom', path: ['amount'], message: "Tutar 0'dan büyük olmalı" });
        return;
      }
      const balance = toMinorUnits(from.balance.amount);
      if (balance !== null && minor > balance) {
        ctx.addIssue({ code: 'custom', path: ['amount'], message: 'Tutar bakiyeden büyük olamaz' });
      }
    });
}

/** Doğrulanmış form değerlerinden API isteği. Parse edilemezse hata fırlatır (şema zaten engellemiş olmalı). */
export function toTransferRequest(
  values: TransferFormValues,
  accounts: readonly Account[],
  expectedFxRate?: string,
): CreateTransferRequest {
  const from = accounts.find((a) => a.iban === values.fromIban);
  const amount = parseUserAmount(values.amount);
  if (!from || amount === null) throw new Error('Form doğrulanmadan istek oluşturulamaz');
  const description = values.description.trim();
  // Domain şemasından geçir: branded tipler (Iban, DecimalString) ve API sözleşmesi tek yerde doğrulanır
  return CreateTransferRequestSchema.parse({
    fromIban: from.iban,
    toIban: values.toIban,
    amount: { amount, currency: from.currency },
    ...(description ? { description } : {}),
    ...(expectedFxRate ? { expectedFxRate } : {}),
  });
}

/**
 * Gün 12: tutar bugün kalan günlük limiti aşıyor mu? Kuruş (BigInt) karşılaştırması; number'a çevrilmez.
 * Şemanın dışında: limit sorgusu seçili hesaba bağlı ve form kurulduktan sonra geliyor. Asıl kontrol backend'de
 * (satır kilidi altında); bu sadece gereksiz bir istek ve "onayladım ama reddedildi" deneyimini önler.
 */
export function exceedsRemaining(amount: Money, remaining: Money): boolean {
  const a = toMinorUnits(amount.amount);
  const r = toMinorUnits(remaining.amount);
  return a !== null && r !== null && a > r;
}
