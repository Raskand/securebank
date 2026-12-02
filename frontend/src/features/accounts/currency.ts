import type { Currency } from '../../domain/money';

/** Para birimlerinin Türkçe adları; yeni bir para birimi eklenirse burası derlenmez. */
export const CURRENCY_LABEL = {
  TRY: 'Türk Lirası',
  USD: 'Amerikan Doları',
  EUR: 'Euro',
} as const satisfies Record<Currency, string>;
