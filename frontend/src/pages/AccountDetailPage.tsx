import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import IconButton from '@mui/material/IconButton';
import Skeleton from '@mui/material/Skeleton';
import TextField from '@mui/material/TextField';
import Tooltip from '@mui/material/Tooltip';
import { ArrowLeft, Copy, Send } from 'lucide-react';
import { Link, useParams } from 'react-router';
import { ResourceNotFound } from '../components/ResourceNotFound';
import { IbanSchema } from '../domain/iban';
import { formatMoney } from '../domain/money';
import { CURRENCY_LABEL } from '../features/accounts/currency';
import { CurrencyIcon } from '../features/accounts/CurrencyIcon';
import { useAccount, useStatement } from '../features/accounts/queries';
import { StatusBadge } from '../features/accounts/StatusBadge';
import { useCopyIban } from '../features/accounts/useCopyIban';
import { StatementTotals } from '../features/statement/StatementTotals';
import { TransactionsGrid } from '../features/statement/TransactionsGrid';
import { useDateRange } from '../features/statement/useDateRange';
import { maskIban } from '../lib/format';
import { userMessage } from '../services/http/errors';

export function AccountDetailPage() {
  const { iban: raw = '' } = useParams();
  const parsed = IbanSchema.safeParse(raw);
  const iban = parsed.success ? parsed.data : undefined;

  const account = useAccount(iban);
  const { range, error: rangeError, setRange } = useDateRange();
  const statement = useStatement(iban, range, rangeError === null && account.isSuccess);
  const copyIban = useCopyIban();

  const notFound =
    !iban || (account.isError && account.error.kind === 'api' && account.error.status === 404);
  if (notFound) {
    return (
      <ResourceNotFound title="Hesap bulunamadı" backTo="/accounts" backLabel="Hesaplarıma dön" />
    );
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
      {account.isError && <Alert severity="error">{userMessage(account.error)}</Alert>}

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
            <p className="flex items-center gap-1 font-mono text-sm text-fg-muted">
              {maskIban(account.data.iban)}
              <Tooltip title="Tam IBAN'ı kopyala">
                <IconButton
                  size="small"
                  aria-label="IBAN'ı kopyala"
                  onClick={() => void copyIban(account.data.iban)}
                >
                  <Copy size={14} aria-hidden />
                </IconButton>
              </Tooltip>
            </p>
          </div>
          <div className="text-right">
            <p className="text-xs font-medium text-fg-muted">Bakiye</p>
            <p
              className="text-2xl font-semibold text-fg tabular-nums"
              data-testid="account-balance"
            >
              {formatMoney(account.data.balance)}
            </p>
          </div>
          <StatusBadge status={account.data.status} />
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

        {statement.isError && <Alert severity="error">{userMessage(statement.error)}</Alert>}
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
