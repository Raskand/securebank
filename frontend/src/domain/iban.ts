import { z } from 'zod';

/**
 * IBAN: boşluklar silinir, büyük harfe çevrilir, biçim kontrol edilir ve "Iban" markası alır.
 * Böylece bir fonksiyon `iban: Iban` istiyorsa, doğrulanmamış bir string verilemez (derleme hatası).
 * Not: mod-97 kontrol hanesi doğrulaması backend'in işi; burada sadece biçim.
 */
export const IbanSchema = z
  .string()
  .transform((value) => value.replace(/\s+/g, '').toUpperCase())
  .pipe(z.string().regex(/^[A-Z]{2}\d{2}[A-Z0-9]{11,30}$/, 'Geçersiz IBAN'))
  .brand<'Iban'>();

export type Iban = z.infer<typeof IbanSchema>;
