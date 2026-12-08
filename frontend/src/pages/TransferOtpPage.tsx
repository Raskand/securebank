import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import Skeleton from '@mui/material/Skeleton';
import { ShieldCheck } from 'lucide-react';
import { Link, useParams } from 'react-router';
import { ResourceNotFound } from '../shared/ui/ResourceNotFound';
import { TransferSummary } from '../features/transfer/TransferSummary';
import { useTransfer } from '../features/transfer/queries';
import { ErrorState } from '../shared/ui/ErrorState';

/** PENDING_OTP yönlendirmesinin hedefi. Kod doğrulama (Redis OTP) Gün 17'de; bugün özet ve bilgi. */
export function TransferOtpPage() {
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
        <div className="card space-y-6">
          <header className="flex items-center gap-3">
            <ShieldCheck size={32} className="text-amber-600" aria-hidden />
            <h1 className="text-2xl font-semibold text-fg">Transfer onayı (OTP)</h1>
          </header>
          <Alert severity="info">
            Yüksek tutarlı transferler tek kullanımlık kodla onaylanır. Onaylanana kadar hesabından
            para çıkmaz. Kod doğrulaması 17. günde (Redis OTP) eklenecek.
          </Alert>
          <TransferSummary transfer={transfer.data} />
          <Button variant="outlined" component={Link} to="/accounts">
            Hesaplarım
          </Button>
        </div>
      )}
    </section>
  );
}
