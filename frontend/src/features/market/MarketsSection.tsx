import Alert from '@mui/material/Alert';
import Skeleton from '@mui/material/Skeleton';
import { lazy, Suspense, useState } from 'react';
import { pairLabel } from '../../domain/market';
import { ErrorState } from '../../shared/ui/ErrorState';
import { formatDateTime } from './format';
import { FxCard } from './FxCard';
import { FxChart } from './FxChart';
import { useFxBoard, useStockBoard } from './queries';

// DataGrid büyük bir paket: hisse tablosu ayrı chunk, kurlar beklemeden görünsün
const StockTable = lazy(() => import('./StockTable').then((m) => ({ default: m.StockTable })));

function UpdatedAt({
  source,
  updatedAt,
  stale,
}: {
  source: string;
  updatedAt: string | null;
  stale: boolean;
}) {
  return (
    <>
      <p className="text-xs text-fg-muted">
        Kaynak: {source}
        {updatedAt && <> · Son güncelleme {formatDateTime(updatedAt)}</>}
      </p>
      {stale && (
        <Alert severity="warning" variant="outlined">
          {updatedAt
            ? 'Veri güncel değil: kaynağa bir süredir ulaşılamıyor, son alınan değerler gösteriliyor.'
            : 'Piyasa verisi henüz alınmadı. İlk toplama tamamlanınca burada görünecek.'}
        </Alert>
      )}
    </>
  );
}

/**
 * Hesaplarım altındaki piyasa bölümü: kur kartları + seçili kurun grafiği + BIST 100 tablosu. Kurlar ve hisseler iki
 * ayrı sorgu: biri hata verirse diğeri gösterilmeye devam eder.
 */
export function MarketsSection() {
  const fx = useFxBoard();
  const stocks = useStockBoard();
  const [selected, setSelected] = useState<string | null>(null);
  const pairs = fx.data?.pairs ?? [];
  const active = pairs.find((p) => pairLabel(p) === selected) ?? pairs[0];

  return (
    <>
      <section aria-labelledby="doviz-kurlari" className="space-y-3">
        <h2
          id="doviz-kurlari"
          className="text-sm font-semibold tracking-wide text-fg-muted uppercase"
        >
          Döviz kurları
        </h2>
        {fx.isPending && (
          <div className="grid grid-cols-2 gap-3 md:grid-cols-3 xl:grid-cols-5" aria-busy="true">
            {Array.from({ length: 5 }, (_, i) => (
              <Skeleton key={i} variant="rounded" height={148} />
            ))}
          </div>
        )}
        {fx.isError && (
          <ErrorState title="Kurlar alınamadı" error={fx.error} onRetry={() => void fx.refetch()} />
        )}
        {fx.isSuccess && (
          <>
            <UpdatedAt {...fx.data} />
            <ul
              className="grid grid-cols-2 gap-3 md:grid-cols-3 xl:grid-cols-5"
              aria-label="Döviz kurları"
            >
              {pairs.map((pair) => (
                <li key={pairLabel(pair)}>
                  <FxCard
                    pair={pair}
                    selected={pair === active}
                    onSelect={() => {
                      setSelected(pairLabel(pair));
                    }}
                  />
                </li>
              ))}
            </ul>
            {active && <FxChart pair={active} />}
          </>
        )}
      </section>

      <section aria-labelledby="bist-100" className="space-y-3">
        <h2 id="bist-100" className="text-sm font-semibold tracking-wide text-fg-muted uppercase">
          BIST 100 hisseleri
        </h2>
        {stocks.isPending && <Skeleton variant="rounded" height={420} aria-busy="true" />}
        {stocks.isError && (
          <ErrorState
            title="Hisse verisi alınamadı"
            error={stocks.error}
            onRetry={() => void stocks.refetch()}
          />
        )}
        {stocks.isSuccess && (
          <>
            <UpdatedAt {...stocks.data} />
            <Suspense fallback={<Skeleton variant="rounded" height={420} />}>
              <StockTable stocks={stocks.data.stocks} />
            </Suspense>
          </>
        )}
      </section>
    </>
  );
}
