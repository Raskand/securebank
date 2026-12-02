import { z } from 'zod';
import { IbanSchema } from './iban';
import { CurrencySchema, MoneySchema } from './money';

/** Backend'deki AccountStatus enum'unun birebir karşılığı. */
export const AccountStatusSchema = z.enum(['ACTIVE', 'FROZEN', 'CLOSED']);
export type AccountStatus = z.infer<typeof AccountStatusSchema>;

/** Backend AccountResponse DTO'su (entity değil!). Şema = tek kaynak; tip şemadan türetilir. */
export const AccountSchema = z.object({
  id: z.uuid(),
  iban: IbanSchema,
  ownerName: z.string().min(1),
  currency: CurrencySchema,
  balance: MoneySchema,
  status: AccountStatusSchema,
});
export type Account = z.infer<typeof AccountSchema>;

export const AccountListSchema = z.array(AccountSchema);
