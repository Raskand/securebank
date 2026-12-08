import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import Skeleton from '@mui/material/Skeleton';
import { CircleCheck } from 'lucide-react';
import { Link, useParams } from 'react-router';
import { ResourceNotFound } from '../components/ResourceNotFound';
import type { TransferStatus } from '../domain/transfer';
import { TransferSummary } from '../features/transfer/TransferSummary';
import { useTransfer } from '../features/transfer/queries';
import { userMessage } from '../services/http/errors';

/** Ham enum yerine Türkçe metin; `satisfies` yeni bir durum eklenince derlemeyi kırar. */
const STATUS_TEXT = {
  COMPLETED: 'Transfer tamamlandı',
  PENDING_OTP: 'Onay bekliyor (OTP)',
  FAILED: 'Transfer başarısız, hesabından para çıkmadı',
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
      {transfer.isError && <Alert severity="error">{userMessage(transfer.error)}</Alert>}
      {transfer.isSuccess && (
        <div className="card space-y-6">
          <header className="flex items-center gap-3">
            <CircleCheck size={32} className="text-emerald-600" aria-hidden />
            <div>
              <h1 className="text-2xl font-semibold text-fg">Dekont</h1>
              <p className="text-sm text-fg-muted">{STATUS_TEXT[transfer.data.status]}</p>
            </div>
          </header>
          <TransferSummary transfer={transfer.data} />
          <div className="flex flex-wrap gap-3">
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
