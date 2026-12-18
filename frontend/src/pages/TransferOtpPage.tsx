import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import Skeleton from '@mui/material/Skeleton';
import { ShieldCheck } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Link, Navigate, useNavigate, useParams } from 'react-router';
import { z } from 'zod';
import { isCompleteOtp, type Transfer } from '../domain/transfer';
import { OtpInput } from '../features/transfer/OtpInput';
import { useConfirmTransfer, useResendOtp, useTransfer } from '../features/transfer/queries';
import { TransferSummary } from '../features/transfer/TransferSummary';
import { isAppError, type AppError } from '../services/http/errors';
import { ErrorState } from '../shared/ui/ErrorState';
import { ResourceNotFound } from '../shared/ui/ResourceNotFound';

/** Transfer formuna dönüşte gösterilecek iptal mesajı (router state ile taşınır) */
export const CANCELLED_NOTICE =
  '3 kez hatalı kod girildiği için transfer iptal edildi. Hesabından para çıkmadı.';

/**
 * Gün 17: 10.000 TL üstü transferin SMS onayı. Backend: POST /transfers/:id/confirm (doğru → COMPLETED, hatalı → 422 +
 * kalan hak, süre doldu → 410, 3. hata → 409 TRANSFER_CANCELLED), POST /transfers/:id/otp (yeni kod).
 */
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
      {/* Yeni kod gelince (önbellek güncellenir) adım yeniden kurulur: geri sayım ve giriş baştan */}
      {transfer.isSuccess && <OtpStep key={transfer.dataUpdatedAt} transfer={transfer.data} />}
    </section>
  );
}

const RemainingSchema = z.number().int().min(0);

function OtpStep({ transfer }: { transfer: Transfer }) {
  const navigate = useNavigate();
  const confirm = useConfirmTransfer(transfer.id);
  const resend = useResendOtp(transfer.id);
  const [code, setCode] = useState('');
  const [message, setMessage] = useState<{ severity: 'error' | 'warning'; text: string } | null>(
    null,
  );
  const [remaining, setRemaining] = useState(transfer.otpRemainingAttempts ?? 3);
  const seconds = useCountdown(transfer.otpExpiresInSeconds ?? 0);
  const expired = seconds === 0;

  // Başka bir sekmede onaylandıysa ya da iptal edildiyse (önbellekteki transfer)
  if (transfer.status === 'COMPLETED')
    return <Navigate to={`/transfer/${transfer.id}/receipt`} replace />;
  if (transfer.status === 'CANCELLED')
    return <Navigate to="/transfer" replace state={{ notice: CANCELLED_NOTICE }} />;

  const handleError = (error: AppError) => {
    if (error.kind !== 'api') {
      setMessage({
        severity: 'error',
        text: 'Bağlantı sorunu. Kod kullanılmadı; tekrar deneyebilirsin.',
      });
      return;
    }
    switch (error.problem.code ?? '') {
      case 'OTP_INVALID': {
        const left = RemainingSchema.safeParse(error.problem.remainingAttempts);
        const value = left.success ? left.data : Math.max(0, remaining - 1);
        setRemaining(value);
        setCode('');
        setMessage({
          severity: 'error',
          text: `Kod hatalı. Kalan deneme hakkın: ${String(value)}.`,
        });
        return;
      }
      case 'TRANSFER_CANCELLED':
        void navigate('/transfer', { replace: true, state: { notice: CANCELLED_NOTICE } });
        return;
      case 'OTP_EXPIRED':
        setMessage({ severity: 'warning', text: 'Kodun süresi doldu. Yeni kod iste.' });
        return;
      case 'OTP_RESEND_LIMIT':
        setMessage({
          severity: 'error',
          text: 'Bu transfer için çok fazla kod istendi. Transferi yeniden başlat.',
        });
        return;
    }
    setMessage({
      severity: 'error',
      text: error.problem.detail ?? 'Onaylanamadı. Hesabından para çıkmadı.',
    });
  };

  const submit = () => {
    if (!isCompleteOtp(code) || confirm.isPending) return;
    setMessage(null);
    confirm.mutate(code, {
      onSuccess: (done) => void navigate(`/transfer/${done.id}/receipt`, { replace: true }),
      onError: (error) => {
        if (isAppError(error)) handleError(error);
      },
    });
  };

  const restart = () => {
    setMessage(null);
    setCode('');
    resend.mutate(undefined, {
      onSuccess: (updated) => setRemaining(updated.otpRemainingAttempts ?? remaining),
      onError: (error) => {
        if (isAppError(error)) handleError(error);
      },
    });
  };

  return (
    <div className="card space-y-6">
      <header className="flex items-center gap-3">
        <ShieldCheck size={32} className="text-amber-600" aria-hidden />
        <h1 className="text-2xl font-semibold text-fg">Transfer onayı (OTP)</h1>
      </header>
      <p className="text-fg-muted">
        Telefonuna gönderilen 6 haneli kodu gir. Onaylanana kadar hesabından para çıkmaz.
      </p>
      <TransferSummary transfer={transfer} />

      <form
        aria-label="Onay kodu formu"
        className="space-y-4"
        onSubmit={(event) => {
          event.preventDefault();
          submit();
        }}
      >
        <OtpInput
          value={code}
          onChange={setCode}
          disabled={expired || confirm.isPending}
          invalid={message?.severity === 'error'}
        />
        <div className="flex items-center justify-between text-sm text-fg-muted">
          <span role="timer" aria-live="off" aria-label="Kalan süre">
            {expired ? 'Süre doldu' : `Kalan süre ${formatSeconds(seconds)}`}
          </span>
          <span aria-live="polite">Kalan deneme hakkı: {remaining}</span>
        </div>

        {message && (
          <Alert severity={message.severity} role="alert">
            {message.text}
          </Alert>
        )}

        {expired ? (
          <Button
            variant="contained"
            fullWidth
            size="large"
            onClick={restart}
            disabled={resend.isPending}
          >
            Tekrar başlat
          </Button>
        ) : (
          <Button
            type="submit"
            variant="contained"
            fullWidth
            size="large"
            disabled={!isCompleteOtp(code) || confirm.isPending}
          >
            Onayla
          </Button>
        )}
      </form>

      <Button variant="text" component={Link} to="/transfer">
        Vazgeç, transfer formuna dön
      </Button>
    </div>
  );
}

/**
 * Sunucunun verdiği kalan süreden geri sayım. Yeni kod gelince bileşen yeniden kurulur (key), sayaç baştan başlar.
 * Saat istemcide kayabilir ama sunucu süresi dolmuş kodu zaten reddeder (410); sayaç sadece kullanıcıya bilgi.
 */
function useCountdown(initialSeconds: number): number {
  const [endsAt] = useState(() => Date.now() + initialSeconds * 1000);
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const timer = setInterval(() => {
      setNow(Date.now());
    }, 1000);
    return () => {
      clearInterval(timer);
    };
  }, []);
  return Math.max(0, Math.ceil((endsAt - now) / 1000));
}

function formatSeconds(total: number): string {
  const m = Math.floor(total / 60);
  const s = total % 60;
  return `${String(m)}:${String(s).padStart(2, '0')}`;
}
