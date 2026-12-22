import Button from '@mui/material/Button';
import Skeleton from '@mui/material/Skeleton';
import MuiTab from '@mui/material/Tab';
import Tabs from '@mui/material/Tabs';
import TextField from '@mui/material/TextField';
import type { GridPaginationModel, GridSortModel } from '@mui/x-data-grid';
import { useState } from 'react';
import { ArrowLeft, Send } from 'lucide-react';
import { Link, Navigate, useLocation, useParams } from 'react-router';
import { ResourceNotFound } from '../shared/ui/ResourceNotFound';
import { IbanSchema } from '../domain/iban';
import { CURRENCY_LABEL } from '../features/accounts/currency';
import { CurrencyIcon } from '../features/accounts/CurrencyIcon';
import { useAccount, useStatement, useTransactionsPage } from '../features/accounts/queries';
import type { DateRange } from '../domain/statement';
import { TransactionSortFieldSchema, type TransactionPageQuery } from '../domain/transaction';
import { ErrorState } from '../shared/ui/ErrorState';
import { IbanText } from '../shared/ui/IbanText';
import { MoneyText } from '../shared/ui/MoneyText';
import { StatusChip } from '../shared/ui/StatusChip';
import { StatementTotals } from '../features/statement/StatementTotals';
import { MonthlySummaryPanel } from '../features/statement/MonthlySummaryPanel';
import { TransactionsGrid } from '../features/statement/TransactionsGrid';
import { useDateRange } from '../features/statement/useDateRange';

type Tab = 'hareketler' | 'aylik';

const DEFAULT_SORT: GridSortModel = [{ field: 'createdAt', sort: 'desc' }];

/** Grid durumu → backend `Pageable` (page/size/sort). Sıralama kaldırılırsa varsayılan: en yeni önce. */
function toPageQuery(
  range: DateRange,
  pagination: GridPaginationModel,
  sortModel: GridSortModel,
): TransactionPageQuery {
  const first = sortModel[0];
  const field = TransactionSortFieldSchema.safeParse(first?.field);
  return {
    from: range.from,
    to: range.to,
    page: pagination.page,
    size: pagination.pageSize,
    sort:
      field.success && first?.sort
        ? { field: field.data, direction: first.sort }
        : { field: 'createdAt', direction: 'desc' },
  };
}

export function AccountDetailPage() {
  const location = useLocation();
  const { iban: raw = '' } = useParams();
  const parsed = IbanSchema.safeParse(raw);
  const iban = parsed.success ? parsed.data : undefined;

  const account = useAccount(iban);
  const { range, error: rangeError, setRange } = useDateRange();
  const statement = useStatement(iban, range, rangeError === null && account.isSuccess);
  const [tab, setTab] = useState<Tab>('hareketler');

  // Gün 11: sunucu tarafı sayfalama ve sıralama
  const [paginationModel, setPaginationModel] = useState<GridPaginationModel>({
    page: 0,
    pageSize: 10,
  });
  const [sortModel, setSortModel] = useState<GridSortModel>(DEFAULT_SORT);
  // Tarih aralığı değişince ilk sayfaya dön (render sırasında: effect + ikinci render yerine)
  const [pagedRange, setPagedRange] = useState(range);
  if (pagedRange.from !== range.from || pagedRange.to !== range.to) {
    setPagedRange(range);
    setPaginationModel((p) => ({ ...p, page: 0 }));
  }
  const transactionsPage = useTransactionsPage(
    iban,
    toPageQuery(range, paginationModel, sortModel),
    rangeError === null && account.isSuccess,
  );

  const notFound =
    !iban || (account.isError && account.error.kind === 'api' && account.error.status === 404);
  if (notFound) {
    return (
      <ResourceNotFound title="Hesap bulunamadı" backTo="/accounts" backLabel="Hesaplarıma dön" />
    );
  }
  // Gün 10: sayfanın ana kaynağı yetki ya da servis yüzünden HİÇ alınamadıysa ilgili durum sayfası.
  // Gün 11 (Gün 10 denetimi): önbellekte veri varken (staleTime 0 ile arka plan yenilemesi düştüyse) ekrandaki geçerli
  // veri bırakılmaz; ağ bandı (AvailabilityBanner) yeter. Dönüş adresi state'te: "Tekrar dene" buraya geri getirir.
  if (account.isError && !account.data) {
    const from = `${location.pathname}${location.search}`;
    if (account.error.kind === 'api' && account.error.status === 403) {
      return <Navigate to="/forbidden" replace />;
    }
    if (
      account.error.kind === 'network' ||
      (account.error.kind === 'api' && account.error.status === 503)
    ) {
      return <Navigate to="/unavailable" state={{ from }} replace />;
    }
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
        // Gün 20: mobilde (375 px) alt alta: başlık + IBAN, bakiye + durum, tam genişlik düğme. Önceden tek flex
        // satırında bakiye IBAN'ın üstüne biniyor, IBAN harf harf kırılıyordu.
        <header className="card flex flex-col gap-4 shadow-sm sm:flex-row sm:flex-wrap sm:items-center">
          <div className="flex min-w-0 flex-1 items-center gap-4">
            <CurrencyIcon currency={account.data.currency} />
            <div className="min-w-0">
              <h1 className="text-xl font-semibold text-fg">
                {account.data.currency} hesabı{' '}
                <span className="text-sm font-normal text-fg-muted">
                  {CURRENCY_LABEL[account.data.currency]}
                </span>
              </h1>
              <IbanText iban={account.data.iban} copyable className="text-sm text-fg-muted" />
            </div>
          </div>
          <div className="flex items-center justify-between gap-4 sm:justify-end">
            <div className="sm:text-right">
              <p className="text-xs font-medium text-fg-muted">Bakiye</p>
              <p className="text-2xl font-semibold text-fg">
                <MoneyText money={account.data.balance} data-testid="account-balance" />
              </p>
            </div>
            <StatusChip status={account.data.status} />
          </div>
          <Button
            className="w-full sm:w-auto"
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

      {/* Gün 12: sekmeler. Hareketler (sayfalı) ve aylık özet (DB procedure'ü) */}
      <Tabs
        value={tab}
        onChange={(_, value: Tab) => {
          setTab(value);
        }}
        aria-label="Hesap bölümleri"
      >
        <MuiTab
          label="Hareketler"
          value="hareketler"
          id="sekme-hareketler"
          aria-controls="panel-hareketler"
        />
        <MuiTab label="Aylık özet" value="aylik" id="sekme-aylik" aria-controls="panel-aylik" />
      </Tabs>

      {tab === 'hareketler' && (
        <div role="tabpanel" id="panel-hareketler" aria-labelledby="sekme-hareketler">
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
                className={
                  statement.isPlaceholderData ? 'opacity-50 transition-opacity' : undefined
                }
              >
                <StatementTotals statement={statement.data} />
              </div>
            )}
            {/* Aralık geçersizken grid hiç çizilmez: yoksa kırmızı hatanın altında "Satır yok" da yazardı */}
            {transactionsPage.isError && (
              <ErrorState
                error={transactionsPage.error}
                title="Hareketler alınamadı"
                onRetry={() => void transactionsPage.refetch()}
              />
            )}
            {account.isSuccess && rangeError === null && (
              <TransactionsGrid
                iban={account.data.iban}
                page={transactionsPage.data}
                loading={transactionsPage.isFetching}
                paginationModel={paginationModel}
                onPaginationModelChange={setPaginationModel}
                sortModel={sortModel}
                onSortModelChange={(model) => {
                  setSortModel(model);
                  setPaginationModel((p) => ({ ...p, page: 0 })); // yeni sıralamada ilk sayfa
                }}
              />
            )}
          </section>
        </div>
      )}
      {tab === 'aylik' && iban && (
        <div role="tabpanel" id="panel-aylik" aria-labelledby="sekme-aylik">
          <MonthlySummaryPanel iban={iban} />
        </div>
      )}
    </section>
  );
}
