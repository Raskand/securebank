import type { Transfer } from '../../domain/transfer';
import { formatMoney } from '../../domain/money';
import { maskIban } from '../../lib/format';

const dateTime = new Intl.DateTimeFormat('tr-TR', {
  dateStyle: 'long',
  timeStyle: 'short',
  timeZone: 'Europe/Istanbul',
});

/** Dekont ve OTP ekranının ortak özeti. IBAN'lar maskeli. */
export function TransferSummary({ transfer }: { transfer: Transfer }) {
  return (
    <dl
      className="grid grid-cols-[auto_1fr] gap-x-6 gap-y-3 text-sm"
      aria-label="Transfer bilgileri"
    >
      <dt className="text-fg-muted">Tutar</dt>
      <dd className="text-2xl font-semibold tabular-nums">{formatMoney(transfer.amount)}</dd>
      <dt className="text-fg-muted">Gönderen</dt>
      <dd className="font-mono">{maskIban(transfer.fromIban)}</dd>
      <dt className="text-fg-muted">Alıcı</dt>
      <dd className="font-mono">{maskIban(transfer.toIban)}</dd>
      <dt className="text-fg-muted">Tarih</dt>
      <dd>{dateTime.format(new Date(transfer.createdAt))}</dd>
      <dt className="text-fg-muted">İşlem no</dt>
      <dd className="font-mono text-xs break-all">{transfer.id}</dd>
    </dl>
  );
}
