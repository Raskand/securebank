import Button from '@mui/material/Button';
import Skeleton from '@mui/material/Skeleton';
import { CircleCheck, CircleX, Clock, Printer } from 'lucide-react';
import { Link, useParams } from 'react-router';
import { ResourceNotFound } from '../shared/ui/ResourceNotFound';
import type { TransferStatus } from '../domain/transfer';
import { TransferSummary } from '../features/transfer/TransferSummary';
import { useTransfer } from '../features/transfer/queries';
import { ErrorState } from '../shared/ui/ErrorState';

/** Ham enum yerine Türkçe metin; `satisfies` yeni bir durum eklenince derlemeyi kırar. */
const STATUS_TEXT = {
  COMPLETED: 'Transfer tamamlandı',
  PENDING_OTP: 'Onay bekliyor (OTP)',
  FAILED: 'Transfer başarısız, hesabından para çıkmadı',
  CANCELLED: 'Transfer iptal edildi, hesabından para çıkmadı',
} as const satisfies Record<TransferStatus, string>;

export function TransferReceiptPage() {
  const { id = '' } = useParams();
  const transfer = useTransfer(id);

  if (transfer.isError && transfer.error.kind === 'api' && transfer.error.status === 404) {
    return (
      <ResourceNotFound title="Transfer bulunamadı" backTo="/transfer" backLabel="Yeni transfer" />
    );
  }

  return (
    <section className="mx-auto max-w-xl space-y-6">
      {transfer.isPending && <Skeleton variant="rounded" height={280} />}
      {transfer.isError && (
        <ErrorState error={transfer.error} onRetry={() => void transfer.refetch()} />
      )}
      {transfer.isSuccess && (
        <div className="card receipt space-y-6">
          <header className="flex items-center gap-3">
            {/* Gün 18: simge duruma göre (iptal edilmiş dekontta yeşil onay işareti yanıltıcıydı) */}
            {transfer.data.status === 'COMPLETED' ? (
              <CircleCheck size={32} className="text-emerald-600" aria-hidden />
            ) : transfer.data.status === 'PENDING_OTP' ? (
              <Clock size={32} className="text-amber-600" aria-hidden />
            ) : (
              <CircleX size={32} className="text-fg-muted" aria-hidden />
            )}
            <div>
              <h1 className="text-2xl font-semibold text-fg">Dekont</h1>
              <p className="text-sm text-fg-muted">{STATUS_TEXT[transfer.data.status]}</p>
            </div>
          </header>
          <TransferSummary transfer={transfer.data} />
          {/* Gün 18: yazdırma. Tarayıcının yazdır penceresi "PDF olarak kaydet"i de sunar; düğmeler basılmaz */}
          <div className="flex flex-wrap gap-3 print:hidden">
            <Button
              variant="outlined"
              startIcon={<Printer size={18} aria-hidden />}
              onClick={() => {
                window.print();
              }}
            >
              Yazdır
            </Button>
            <Button variant="contained" component={Link} to="/accounts">
              Hesaplarım
            </Button>
            <Button variant="outlined" component={Link} to="/transfer">
              Yeni transfer
            </Button>
          </div>
        </div>
      )}
    </section>
  );
}
