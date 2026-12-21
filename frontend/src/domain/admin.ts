import { z } from 'zod';
import { AccountStatusSchema } from './account';
import { IbanSchema } from './iban';
import { CurrencySchema } from './money';

/**
 * Gün 18: backend AdminAccountResponse. Müşterinin AccountSchema'sından farkı: bakiye yok (dondurma kararı için
 * gerekmez), sahibin kullanıcı adı var. IBAN tam gelir (işlem ucuna o gider); ekranda maskeli gösterilir.
 */
export const AdminAccountSchema = z.object({
  id: z.uuid(),
  iban: IbanSchema,
  ownerUsername: z.string().min(1),
  currency: CurrencySchema,
  status: AccountStatusSchema,
});
export type AdminAccount = z.infer<typeof AdminAccountSchema>;
export const AdminAccountListSchema = z.array(AdminAccountSchema);

/** Backend araması bu uzunluktan kısa terimde boş döner; önyüz hiç istek atmaz. */
export const ADMIN_SEARCH_MIN = 3;

/** Backend AccountStatusChangeRequest: gerekçe 5–200 karakter (boşluklar kırpılır). */
export const AccountStatusChangeSchema = z.object({
  reason: z
    .string()
    .trim()
    .min(5, { error: 'Gerekçe en az 5 karakter olmalı' })
    .max(200, { error: 'Gerekçe en fazla 200 karakter olabilir' }),
});
export type AccountStatusChange = z.infer<typeof AccountStatusChangeSchema>;
