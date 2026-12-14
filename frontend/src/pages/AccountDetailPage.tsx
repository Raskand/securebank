import Button from '@mui/material/Button';
import Skeleton from '@mui/material/Skeleton';
import TextField from '@mui/material/TextField';
import { ArrowLeft, Send } from 'lucide-react';
import { Link, Navigate, useParams } from 'react-router';
import { ResourceNotFound } from '../shared/ui/ResourceNotFound';
import { IbanSchema } from '../domain/iban';
import { CURRENCY_LABEL } from '../features/accounts/currency';
import { CurrencyIcon } from '../features/accounts/CurrencyIcon';
import { useAccount, useStatement } from '../features/accounts/queries';
import { ErrorState } from '../shared/ui/ErrorState';
import { IbanText } from '../shared/ui/IbanText';
import { MoneyText } from '../shared/ui/MoneyText';
import { StatusChip } from '../shared/ui/StatusChip';
import { StatementTotals } from '../features/statement/StatementTotals';
import { TransactionsGrid } from '../features/statement/TransactionsGrid';
import { useDateRange } from '../features/statement/useDateRange';

export function AccountDetailPage() {
  const { iban: raw = '' } = useParams();
  const parsed = IbanSchema.safeParse(raw);
  const iban = parsed.success ? parsed.data : undefined;

  const account = useAccount(iban);
  const { range, error: rangeError, setRange } = useDateRange();
  const statement = useStatement(iban, range, rangeError === null && account.isSuccess);

  const notFound =
    !iban || (account.isError && account.error.kind === 'api' && account.error.status === 404);
  if (notFound) {
    return (
      <ResourceNotFound title="Hesap bulunamadı" backTo="/accounts" backLabel="Hesaplarıma dön" />
    );
  }
  // Gün 10: sayfanın ana kaynağı yetki ya da servis yüzünden alınamadıysa ilgili durum sayfası
  if (account.isError && account.error.kind === 'api' && account.error.status === 403) {
    return <Navigate to="/forbidden" replace />;
  }
  if (
    account.isError &&
    (account.error.kind === 'network' ||
      (account.error.kind === 'api' && account.error.status === 503))
  ) {
    return <Navigate to="/unavailable" replace />;
  }

  return (
    <section className="space-y-6">
      <Button
        component={Link}
        to="/accounts"
        startIcon={<ArrowLeft size={18} aria-hidden />}
        size="small"
      >
        Hesaplarım
      </Button>

      {account.isPending && <Skeleton variant="rounded" height={120} />}
      {account.isError && (
        <ErrorState error={account.error} onRetry={() => void account.refetch()} />
      )}

      {account.isSuccess && (
        <header className="card flex flex-wrap items-center gap-4 shadow-sm">
          <CurrencyIcon currency={account.data.currency} />
          <div className="min-w-0 flex-1">
            <h1 className="text-xl font-semibold text-fg">
              {account.data.currency} hesabı{' '}
              <span className="text-sm font-normal text-fg-muted">
                {CURRENCY_LABEL[account.data.currency]}
              </span>
            </h1>
            <IbanText iban={account.data.iban} copyable className="text-sm text-fg-muted" />
          </div>
          <div className="text-right">
            <p className="text-xs font-medium text-fg-muted">Bakiye</p>
            <p className="text-2xl font-semibold text-fg">
              <MoneyText money={account.data.balance} data-testid="account-balance" />
            </p>
          </div>
          <StatusChip status={account.data.status} />
          <Button
            variant="contained"
            component={Link}
            // Hesap id'si (IBAN değil): URL geçmişe, log'lara ve Referer'a gider (Gün 3 denetimi önerisi)
            to={`/transfer?hesap=${account.data.id}`}
            startIcon={<Send size={18} aria-hidden />}
            disabled={account.data.status !== 'ACTIVE'}
          >
            Para gönder
          </Button>
        </header>
      )}

      <section aria-labelledby="ekstre" className="space-y-4">
        <div className="flex flex-wrap items-end justify-between gap-3">
          <h2 id="ekstre" className="text-lg font-semibold text-fg">
            Hesap hareketleri
          </h2>
          <div className="flex flex-wrap gap-3">
            <TextField
              type="date"
              size="small"
              label="Başlangıç"
              value={range.from}
              onChange={(e) => setRange({ from: e.target.value })}
              slotProps={{ inputLabel: { shrink: true } }}
              error={rangeError !== null}
            />
            <TextField
              type="date"
              size="small"
              label="Bitiş"
              value={range.to}
              onChange={(e) => setRange({ to: e.target.value })}
              slotProps={{ inputLabel: { shrink: true } }}
              error={rangeError !== null}
              helperText={rangeError ?? undefined}
            />
          </div>
        </div>

        {statement.isError && (
          <ErrorState error={statement.error} onRetry={() => void statement.refetch()} />
        )}
        {/*
          Geçersiz aralıkta sorgu atılmaz (skipToken), ama keepPreviousData önceki aralığın verisini tutar. Kırmızı tarih
          alanlarının altında BAŞKA bir aralığın rakamları görünmesin: hata varken veri gösterilmez (Gün 4 denetimi).
        */}
        {rangeError === null && statement.data && (
          <div
            aria-busy={statement.isPlaceholderData}
            className={statement.isPlaceholderData ? 'opacity-50 transition-opacity' : undefined}
          >
            <StatementTotals statement={statement.data} />
          </div>
        )}
        {/* Aralık geçersizken grid hiç çizilmez: yoksa kırmızı hatanın altında "Satır yok" da yazardı */}
        {account.isSuccess && rangeError === null && (
          <TransactionsGrid
            iban={account.data.iban}
            transactions={statement.data?.transactions ?? []}
            loading={statement.isFetching}
          />
        )}
      </section>
    </section>
  );
}
