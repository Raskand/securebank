import { zodResolver } from '@hookform/resolvers/zod';
import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import InputAdornment from '@mui/material/InputAdornment';
import MenuItem from '@mui/material/MenuItem';
import Skeleton from '@mui/material/Skeleton';
import TextField from '@mui/material/TextField';
import { Send } from 'lucide-react';
import { useQueryClient } from '@tanstack/react-query';
import { useMemo, useRef, useState } from 'react';
import { Controller, useForm, useWatch } from 'react-hook-form';
import { useLocation, useNavigate, useSearchParams } from 'react-router';
import { z } from 'zod';
import type { Account } from '../domain/account';
import type { CreateTransferRequest } from '../domain/transfer';
import { formatMoney } from '../domain/money';
import { accountKeys, useAccountLimits, useAccounts } from '../features/accounts/queries';
import { DailyLimitBar } from '../features/transfer/DailyLimitBar';
import { transferErrorMessage, UNCERTAIN_MESSAGE } from '../features/transfer/errorMessage';
import { FAILURE } from '../features/transfer/failureMessages';
import { FxPreview } from '../features/transfer/FxPreview';
import { currentQuote, useFxPreview } from '../features/transfer/useFxPreview';
import type { FxQuote } from '../domain/fx';
import { TransferConfirmDialog } from '../features/transfer/TransferConfirmDialog';
import {
  buildTransferFormSchema,
  exceedsRemaining,
  toTransferRequest,
  type TransferFormValues,
} from '../features/transfer/transferFormSchema';
import {
  isUncertain,
  useCreateTransfer,
  useIdempotencyKey,
} from '../features/transfer/useCreateTransfer';
import { requestDigest } from '../features/transfer/pendingTransferStore';
import { IbanText } from '../shared/ui/IbanText';
import { MoneyText } from '../shared/ui/MoneyText';
import { StatusChip } from '../shared/ui/StatusChip';
import { isAppError } from '../services/http/errors';
import { applyFieldErrors } from '../shared/lib/apiErrors';
import { ErrorState } from '../shared/ui/ErrorState';
import { PageHeader } from '../shared/ui/PageHeader';

const CURRENCY_SYMBOL = { TRY: '₺', USD: '$', EUR: '€' } as const;

/** Gün 17: başka sayfadan (OTP iptali) gelen bilgi mesajı */
const NoticeStateSchema = z.object({ notice: z.string() });

export function TransferPage() {
  const accounts = useAccounts();

  return (
    <section className="mx-auto max-w-xl space-y-6">
      <PageHeader title="Para Transferi" />
      {accounts.isPending && <Skeleton variant="rounded" height={320} />}
      {accounts.isError && (
        <ErrorState error={accounts.error} onRetry={() => void accounts.refetch()} />
      )}
      {accounts.isSuccess && <TransferForm accounts={accounts.data} />}
    </section>
  );
}

function TransferForm({ accounts }: { accounts: readonly Account[] }) {
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const preselected = accounts.find((a) => a.id === params.get('hesap') && a.status === 'ACTIVE');
  const firstActive = accounts.find((a) => a.status === 'ACTIVE');

  const schema = useMemo(() => buildTransferFormSchema(accounts), [accounts]);
  const form = useForm<TransferFormValues, unknown, TransferFormValues>({
    resolver: zodResolver(schema),
    mode: 'onTouched',
    defaultValues: {
      fromIban: (preselected ?? firstActive)?.iban ?? '',
      toIban: '',
      amount: '',
      description: '',
    },
  });

  // Onay bekleyen istek ve SHA-256 özeti (özet: belirsiz kayıtla karşılaştırma için; istek düz metin saklanmaz)
  const [pending, setPending] = useState<{
    request: CreateTransferRequest;
    digest: string | null;
    /** Gün 18: dövizli transferde onaylanan kur ve karşılığı (dialog'da gösterilir). */
    fx: FxQuote | undefined;
  } | null>(null);
  const pendingRequest = pending?.request ?? null;
  const [banner, setBanner] = useState<{
    severity: 'error' | 'warning';
    text: string;
    /** Gün 11: 409 çakışmasında "Tekrar dene" aynı isteği yeniden onaya getirir. */
    retry?: CreateTransferRequest;
    /** Gün 19 (Gün 18 denetimi): tekrar onay penceresi aynı kuru ve karşı tutarı göstersin */
    retryFx?: FxQuote | undefined;
  } | null>(null);
  const queryClient = useQueryClient();
  const mutation = useCreateTransfer();
  const idempotency = useIdempotencyKey();
  // State güncellemesi asenkron: aynı "tick"teki iki tıklama ikisi de isPending=false görebilir. Ref senkron kilit.
  const inFlight = useRef(false);

  // useWatch: abonelik tabanlı; form.watch() React Compiler ile memoize edilemez (lint uyarısı)
  const fromIban = useWatch({ control: form.control, name: 'fromIban' });
  const from = accounts.find((a) => a.iban === fromIban);
  // Gün 17: alıcı kendi hesabımsa ve para birimi farklıysa döviz transferi (kur önizlemesi)
  const toIbanInput = useWatch({ control: form.control, name: 'toIban' });
  const amountInput = useWatch({ control: form.control, name: 'amount' });
  const normalizedTo = toIbanInput.replace(/\s+/g, '').toUpperCase();
  const fxTarget = accounts.find(
    (a) => a.iban === normalizedTo && from !== undefined && a.currency !== from.currency,
  );
  const fxPreview = useFxPreview(from, fxTarget, amountInput);
  // Gün 17: OTP ekranından iptal sonrası dönüş mesajı
  const location = useLocation();
  const notice = NoticeStateSchema.safeParse(location.state).data?.notice;
  const limits = useAccountLimits(from?.iban);

  const onValid = async (values: TransferFormValues) => {
    setBanner(null);
    // Gün 17 fix: dövizli transferde gösterilen kur istekte; işlem anında farklıysa 409 FX_RATE_CHANGED
    // Gün 18 (Gün 17 fix denetimi, Sorun 2): kur alınamadıysa ya da önizleme bu tutara ait değilse (debounce /
    // keepPreviousData) gönderme: expectedFxRate'siz istek kullanıcının görmediği bir kurla işlenirdi.
    const fxQuote = fxTarget ? currentQuote(fxPreview, values.amount) : undefined;
    if (fxTarget && !fxQuote) {
      form.setError('amount', {
        message: 'Güncel kur alınamadı. Kur önizlemesi görünmeden dövizli transfer gönderilemez.',
      });
      return;
    }
    const request = toTransferRequest(values, accounts, fxQuote?.rate);
    // Gün 12: günlük limit (limit verisi bu hesabınsa)
    if (limits.data && from && exceedsRemaining(request.amount, limits.data.remainingToday)) {
      form.setError('amount', {
        message: `Günlük limitini aşıyor. Bugün kalan: ${formatMoney(limits.data.remainingToday)}`,
      });
      return;
    }
    const salt = idempotency.uncertainSalt;
    try {
      // Özet sadece belirsiz bir önceki istek varsa gerekli (karşılaştırma için, aynı tuzla)
      setPending({
        request,
        digest: salt ? await requestDigest(request, salt) : null,
        fx: fxQuote,
      });
    } catch {
      // crypto.subtle güvensiz bağlamda (HTTPS/localhost dışı) yok: sessizce hiçbir şey olmaması yerine söyle
      setBanner({
        severity: 'error',
        text: 'Transfer hazırlanamadı. Sayfayı yenileyip tekrar dene.',
      });
    }
  };

  const confirm = async () => {
    if (!pending || inFlight.current) return;
    inFlight.current = true;
    const { request } = pending;
    const idempotencyKey = idempotency.take();
    try {
      const result = await mutation.mutateAsync({ request, idempotencyKey });
      // Buraya geldiysek yanıt KESİN: başarı ya da iş hatası. Sonraki gönderim yeni anahtar alır.
      idempotency.settle('definitive');
      switch (result.outcome) {
        case 'SUCCESS': {
          const { transfer } = result;
          switch (transfer.status) {
            case 'COMPLETED':
              void navigate(`/transfer/${transfer.id}/receipt`);
              return;
            case 'PENDING_OTP':
              void navigate(`/transfer/${transfer.id}/otp`);
              return;
            case 'FAILED':
            case 'CANCELLED':
              setBanner({
                severity: 'error',
                text: 'Transfer tamamlanamadı. Hesabından para çıkmadı.',
              });
              setPending(null);
              return;
          }
          return;
        }
        case 'FAILED': {
          const failure = FAILURE[result.reason];
          form.setError(failure.field, { message: result.message || failure.message });
          setBanner({ severity: 'error', text: failure.message });
          setPending(null);
          return;
        }
      }
    } catch (error) {
      if (isUncertain(error)) {
        // Anahtar korunur: aynı (ya da değiştirilmiş) istek aynı anahtarla gider, backend çift transferi engeller
        // Özet hesaplanamasa da (null) anahtar korunur: belirsizlikte güvenli taraf
        idempotency.settle(
          'uncertain',
          await requestDigest(request, idempotencyKey).catch(() => null),
        );
        setBanner({ severity: 'warning', text: UNCERTAIN_MESSAGE });
      } else if (isAppError(error) && error.kind === 'api' && error.status === 429) {
        // Gün 17 fix: sınır aşıldı, istek İŞLENMEDİ. Ama anahtar atılmaz: bu, sonucu belirsiz kalmış bir isteğin
        // tekrarı olabilir; sonraki deneme yine aynı anahtarla gitmeli (yeni anahtar = olası çift transfer).
        setBanner({ severity: 'warning', text: transferErrorMessage(error) });
      } else {
        idempotency.settle('definitive');
        if (isAppError(error) && error.kind === 'api' && error.problem.code === 'FX_RATE_CHANGED') {
          // Gün 17 fix: transfer yapılmadı; önizleme yeni kurla tazelenir, kullanıcı yeni tutarı görüp tekrar onaylar
          void queryClient.invalidateQueries({ queryKey: ['fx'] });
          setBanner({
            severity: 'warning',
            text: 'Kur değişti, transfer yapılmadı. Yeni kurla hesabına geçecek tutarı kontrol edip tekrar onayla.',
          });
          setPending(null);
          return;
        }
        // Gün 9: Spring'in doğrulama hataları (400 + errors) ilgili alanların altında
        if (
          applyFieldErrors(error, form.setError, ['fromIban', 'toIban', 'amount', 'description'], {
            'amount.amount': 'amount',
            'amount.currency': 'amount',
          })
        ) {
          setBanner({ severity: 'error', text: 'Formdaki işaretli alanları düzelt.' });
          setPending(null);
          return;
        }
        if (
          isAppError(error) &&
          error.kind === 'api' &&
          error.problem.code === 'CONCURRENT_MODIFICATION'
        ) {
          // Gün 11: 409 eşzamanlılık çatışması. Backend hiçbir şey yazmadı (rollback). Bakiyeler tazelenir, aynı istek
          // kullanıcının onayıyla yeniden gönderilebilir. Otomatik tekrar YOK: para işleminde her deneme bilinçli olmalı.
          void queryClient.invalidateQueries({ queryKey: accountKeys.all });
          setBanner({
            severity: 'warning',
            text: 'Hesabın aynı anda başka bir işlemle güncellendi; transfer yapılmadı. Güncel bakiyeyle tekrar deneyebilirsin.',
            retry: request,
            retryFx: pending.fx,
          });
          setPending(null);
          return;
        }
        if (
          isAppError(error) &&
          error.kind === 'api' &&
          error.problem.code === 'IDEMPOTENCY_KEY_REUSED'
        ) {
          // Önceki (belirsiz) transfer işlenmiş. Değiştirilmiş isteği formda bırakmak, kullanıcının onu "düzeltme"
          // sanıp yeni anahtarla bilinçsizce İKİNCİ transferi göndermesine yol açardı: form sıfırlanır.
          form.reset();
        }
        setBanner({
          severity: 'error',
          text: isAppError(error) ? transferErrorMessage(error) : 'Beklenmeyen bir hata oluştu.',
        });
      }
      setPending(null);
    } finally {
      inFlight.current = false;
    }
  };

  return (
    <>
      {notice && !banner && <Alert severity="warning">{notice}</Alert>}
      {banner && (
        <Alert
          severity={banner.severity}
          onClose={() => setBanner(null)}
          action={
            banner.retry && (
              <Button
                color="inherit"
                size="small"
                onClick={() => {
                  const { retry, retryFx } = banner;
                  setBanner(null);
                  if (retry) setPending({ request: retry, digest: null, fx: retryFx });
                }}
              >
                Tekrar dene
              </Button>
            )
          }
        >
          {banner.text}
        </Alert>
      )}
      <form
        noValidate
        className="card space-y-5"
        aria-label="Transfer formu"
        onSubmit={(e) => void form.handleSubmit(onValid)(e)}
      >
        <Controller
          control={form.control}
          name="fromIban"
          render={({ field, fieldState }) => (
            <TextField
              {...field}
              select
              fullWidth
              label="Gönderen hesap"
              error={!!fieldState.error}
              helperText={
                fieldState.error?.message ??
                (from ? `Kullanılabilir bakiye: ${formatMoney(from.balance)}` : ' ')
              }
            >
              {accounts.map((a) => (
                <MenuItem key={a.id} value={a.iban} disabled={a.status !== 'ACTIVE'}>
                  <span className="flex w-full items-center justify-between gap-3">
                    <span>
                      {a.currency} hesabı{' '}
                      <IbanText iban={a.iban} className="text-xs text-fg-muted" />
                    </span>
                    {a.status === 'ACTIVE' ? (
                      <MoneyText money={a.balance} className="text-sm" />
                    ) : (
                      <StatusChip status={a.status} />
                    )}
                  </span>
                </MenuItem>
              ))}
            </TextField>
          )}
        />

        <Controller
          control={form.control}
          name="toIban"
          render={({ field, fieldState }) => (
            <TextField
              {...field}
              fullWidth
              label="Alıcı IBAN"
              placeholder="TR00 0000 0000 0000 0000 0000 00"
              autoComplete="off"
              slotProps={{ htmlInput: { spellCheck: false, className: 'font-mono' } }}
              error={!!fieldState.error}
              helperText={fieldState.error?.message ?? ' '}
            />
          )}
        />

        <Controller
          control={form.control}
          name="amount"
          render={({ field, fieldState }) => (
            <TextField
              {...field}
              fullWidth
              label="Tutar"
              placeholder="0,00"
              autoComplete="off"
              slotProps={{
                htmlInput: { inputMode: 'decimal' },
                input: {
                  endAdornment: from && (
                    <InputAdornment position="end">{CURRENCY_SYMBOL[from.currency]}</InputAdornment>
                  ),
                },
              }}
              error={!!fieldState.error}
              helperText={fieldState.error?.message ?? ' '}
            />
          )}
        />
        {from && fxTarget && <FxPreview from={from} to={fxTarget} preview={fxPreview} />}
        {limits.data && <DailyLimitBar limits={limits.data} />}

        <Controller
          control={form.control}
          name="description"
          render={({ field, fieldState }) => (
            <TextField
              {...field}
              fullWidth
              label="Açıklama (isteğe bağlı)"
              slotProps={{ htmlInput: { maxLength: 140 } }}
              error={!!fieldState.error}
              helperText={fieldState.error?.message ?? `${String(field.value.length)}/140`}
            />
          )}
        />

        <Button
          type="submit"
          variant="contained"
          size="large"
          fullWidth
          startIcon={<Send size={18} aria-hidden />}
          disabled={mutation.isPending}
        >
          Devam et
        </Button>
      </form>

      <TransferConfirmDialog
        request={pendingRequest}
        fx={pending?.fx}
        pending={mutation.isPending}
        uncertainWarning={pending !== null && idempotency.differsFromUncertain(pending.digest)}
        onConfirm={() => void confirm()}
        onCancel={() => setPending(null)}
      />
    </>
  );
}
