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
 * Gün 18 (Gün 17 fix denetimi, Sorun 3): sayfa açıldığında transfer zaten iptal. Nedenini bilmiyoruz (süre aşımı, başka
 * sekmede hatalı kod...): "3 hatalı kod" demek yanlış olabilir, nötr metin.
 */
export const ALREADY_CANCELLED_NOTICE = 'Bu transfer iptal edilmiş. Hesabından para çıkmadı.';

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
      {/* Gün 18: veri varken (ör. doğrulama refetch'i başarısız) adım ekrandan kalkmaz; girilen durum korunur */}
      {transfer.isError && !transfer.data && (
        <ErrorState error={transfer.error} onRetry={() => void transfer.refetch()} />
      )}
      {transfer.data && <OtpStep transfer={transfer.data} refetch={transfer.refetch} />}
    </section>
  );
}

const RemainingSchema = z.number().int().min(0);

function OtpStep({
  transfer,
  refetch,
}: {
  transfer: Transfer;
  refetch: () => Promise<{ data?: Transfer | undefined; isError: boolean }>;
}) {
  const navigate = useNavigate();
  const confirm = useConfirmTransfer(transfer.id);
  const resend = useResendOtp(transfer.id);
  const [code, setCode] = useState('');
  const [message, setMessage] = useState<{ severity: 'error' | 'warning'; text: string } | null>(
    null,
  );
  const [remaining, setRemaining] = useState(transfer.otpRemainingAttempts ?? 3);
  // Yeni kod gelince (Tekrar başlat) sayaç yeniden kurulur (key); kalan süre sunucudan
  const [codeVersion, setCodeVersion] = useState(0);
  const [codeSeconds, setCodeSeconds] = useState(transfer.otpExpiresInSeconds ?? 0);
  const [timerExpired, setTimerExpired] = useState((transfer.otpExpiresInSeconds ?? 0) === 0);
  // Gün 17 fix: sunucu 410 dediyse (kod tüketildi/süresi doldu) sayacı beklemeden "Tekrar başlat" görünür
  const [serverExpired, setServerExpired] = useState(false);
  const expired = timerExpired || serverExpired;
  // Hatalı koddan sonra giriş yeniden kurulur: kutular temiz, odak ilk kutuda
  const [attempt, setAttempt] = useState(0);

  // Başka bir sekmede onaylandıysa ya da iptal edildiyse (önbellekteki transfer)
  if (transfer.status === 'COMPLETED')
    return <Navigate to={`/transfer/${transfer.id}/receipt`} replace />;
  if (transfer.status === 'CANCELLED')
    return <Navigate to="/transfer" replace state={{ notice: ALREADY_CANCELLED_NOTICE }} />;

  const handleError = (error: AppError) => {
    if (error.kind !== 'api' || error.status >= 500) {
      // Gün 17 fix: sonuç BELİRSİZ (ağ, zaman aşımı, 5xx): onay sunucuda tamamlanmış olabilir. "Kod kullanılmadı"
      // demek yanlış güvence verirdi (kullanıcı vazgeçip yeniden transfer başlatabilir: çift ödeme). Durum sorulur.
      // Gün 18: uyarı refetch BAŞLAMADAN görünür (yavaş ağda kullanıcı "ne oldu?" diye beklemesin)
      setMessage({
        severity: 'warning',
        text: 'Onay sonucu doğrulanamadı, transfer durumu kontrol ediliyor…',
      });
      void refetch().then((result) => {
        if (result.isError) {
          setMessage({
            severity: 'warning',
            text: 'Onay sonucu doğrulanamadı ve transfer durumu da alınamadı. Yeni transfer başlatmadan önce hesap hareketlerini kontrol et.',
          });
          return;
        }
        if (result.data?.status === 'COMPLETED') {
          void navigate(`/transfer/${transfer.id}/receipt`, { replace: true });
          return;
        }
        setMessage({
          severity: 'warning',
          text: 'Onay sonucu doğrulanamadı. Transfer hâlâ onay bekliyor görünüyor; kodu tekrar girebilirsin. Yeni transfer başlatmadan önce hesap hareketlerini kontrol et.',
        });
      });
      return;
    }
    switch (error.problem.code ?? '') {
      case 'OTP_INVALID': {
        const left = RemainingSchema.safeParse(error.problem.remainingAttempts);
        const value = left.success ? left.data : Math.max(0, remaining - 1);
        setRemaining(value);
        setCode('');
        setAttempt((n) => n + 1);
        setMessage({
          severity: 'error',
          text: `Kod hatalı. Kalan deneme hakkın: ${String(value)}.`,
        });
        return;
      }
      case 'TRANSFER_CANCELLED':
        // Gün 17 fix: nedeni backend söylüyor (3 hatalı kod / onay süresi doldu); hepsi "3 hatalı kod" değil
        void navigate('/transfer', {
          replace: true,
          state: { notice: error.problem.detail ?? CANCELLED_NOTICE },
        });
        return;
      case 'OTP_EXPIRED':
        setServerExpired(true);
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
      onSuccess: (updated) => {
        setRemaining(updated.otpRemainingAttempts ?? remaining);
        setCodeSeconds(updated.otpExpiresInSeconds ?? 0);
        setCodeVersion((v) => v + 1);
        setTimerExpired((updated.otpExpiresInSeconds ?? 0) === 0);
        setServerExpired(false);
      },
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
          key={attempt}
          autoFocus
          value={code}
          onChange={setCode}
          disabled={expired || confirm.isPending}
          invalid={message?.severity === 'error'}
        />
        <div className="flex items-center justify-between text-sm text-fg-muted">
          <Countdown
            key={codeVersion}
            seconds={codeSeconds}
            expired={expired}
            onExpire={() => {
              setTimerExpired(true);
            }}
          />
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
 * Sunucunun verdiği kalan süreden geri sayım. Yeni kod gelince yeniden kurulur (key), sayaç baştan başlar. Süre bitince
 * `onExpire` bir kez çağrılır (zamanlayıcı geri çağrısında, render sırasında değil). Saat istemcide kayabilir ama
 * sunucu süresi dolmuş kodu zaten reddeder (410); sayaç sadece kullanıcıya bilgi.
 */
function Countdown({
  seconds,
  expired,
  onExpire,
}: {
  seconds: number;
  expired: boolean;
  onExpire: () => void;
}) {
  const [endsAt] = useState(() => Date.now() + seconds * 1000);
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const timer = setInterval(() => {
      const current = Date.now();
      setNow(current);
      if (current >= endsAt) {
        clearInterval(timer);
        onExpire();
      }
    }, 1000);
    return () => {
      clearInterval(timer);
    };
  }, [endsAt, onExpire]);
  const left = Math.max(0, Math.ceil((endsAt - now) / 1000));
  return (
    <span role="timer" aria-live="off" aria-label="Kalan süre">
      {expired || left === 0 ? 'Süre doldu' : `Kalan süre ${formatSeconds(left)}`}
    </span>
  );
}

function formatSeconds(total: number): string {
  const m = Math.floor(total / 60);
  const s = total % 60;
  return `${String(m)}:${String(s).padStart(2, '0')}`;
}
