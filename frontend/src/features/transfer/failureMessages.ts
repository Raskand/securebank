import type { FailureReason } from '../../domain/transfer';
import type { TransferFormValues } from './transferFormSchema';

/**
 * Backend FailureReason → kullanıcı mesajı ve ilgili form alanı. `satisfies Record<FailureReason, ...>`:
 * backend'e yeni bir sebep eklenirse (contract.test.ts yakalar) burası da derlenmez.
 */
export const FAILURE = {
  SAME_ACCOUNT: { field: 'toIban', message: 'Gönderen ve alıcı hesap aynı olamaz.' },
  CURRENCY_MISMATCH: { field: 'toIban', message: 'Alıcı hesabın para birimi farklı.' },
  INSUFFICIENT_BALANCE: {
    field: 'amount',
    message: 'Bakiye yetersiz. Bakiye siz formu doldururken değişmiş olabilir.',
  },
  ACCOUNT_NOT_ACTIVE: { field: 'fromIban', message: 'Hesaplardan biri bloke ya da kapalı.' },
  INVALID_AMOUNT: { field: 'amount', message: 'Tutar geçersiz.' },
  // Gün 12: backend mesajı (kalan limit dahil) alanın altında, bu metin bantta
  DAILY_LIMIT_EXCEEDED: {
    field: 'amount',
    message:
      'Günlük transfer limitin bu tutara yetmiyor. Daha küçük bir tutar dene ya da yarın tekrar gönder.',
  },
} as const satisfies Record<FailureReason, { field: keyof TransferFormValues; message: string }>;
