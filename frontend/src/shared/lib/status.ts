import type { AccountStatus } from '../../domain/account';
import type { TransactionStatus } from '../../domain/transaction';
import type { TransferStatus } from '../../domain/transfer';

export type Status = AccountStatus | TransactionStatus | TransferStatus;
export type Tone = 'success' | 'warning' | 'danger' | 'neutral';

/**
 * Tüm durumlar için tek rozet (Gün 7 refactor: hesap durumu için `StatusBadge`, işlem durumu için düz metin,
 * dekontta ham enum vardı). `satisfies Record<Status, …>`: backend'e yeni bir durum eklenince (contract.test yakalar)
 * burası derlenmez, ekranda etiketsiz enum görünmez.
 *
 * Okunurluk: açık zemin + koyu yazı + ince çerçeve + nokta (dolgun zeminde beyaz küçük yazının kontrastı düşüktü).
 * Renk tek başına anlam taşımaz: etiket her zaman yazılı.
 */
export const STATUS = {
  ACTIVE: { label: 'Aktif', tone: 'success' },
  FROZEN: { label: 'Bloke', tone: 'warning' },
  CLOSED: { label: 'Kapalı', tone: 'neutral' },
  PENDING: { label: 'Bekliyor', tone: 'warning' },
  PENDING_OTP: { label: 'Onay bekliyor', tone: 'warning' },
  COMPLETED: { label: 'Tamamlandı', tone: 'success' },
  FAILED: { label: 'Başarısız', tone: 'danger' },
  CANCELLED: { label: 'İptal edildi', tone: 'neutral' },
} as const satisfies Record<Status, { label: string; tone: Tone }>;

export const statusLabel = (status: Status): string => STATUS[status].label;
