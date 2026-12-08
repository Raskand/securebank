import Alert from '@mui/material/Alert';
import Button from '@mui/material/Button';
import Skeleton from '@mui/material/Skeleton';
import { lazy, Suspense } from 'react';
import { userMessage } from '../../services/http/errors';
import { FxCarousel } from './FxCarousel';
import { useMarketOverview } from './queries';

// DataGrid büyük (~580 kB): sadece bu bölüm görününce indirilir, Hesaplarım'ın ilk açılışı hafif kalır
const MarketTables = lazy(() => import('./MarketTables'));

const asOfFormat = new Intl.DateTimeFormat('tr-TR', {
  dateStyle: 'medium',
  timeStyle: 'short',
  timeZone: 'Europe/Istanbul',
});

/** "Piyasalar": döner kur kartları + sıralanabilir piyasa tabloları. */
export function MarketsSection() {
  const market = useMarketOverview();

  return (
    <section aria-labelledby="piyasalar" className="space-y-3">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h2 id="piyasalar" className="text-sm font-semibold tracking-wide text-fg-muted uppercase">
          Piyasalar
        </h2>
        {market.isSuccess && (
          <p className="text-xs text-fg-muted">
            Temsili veri · {asOfFormat.format(new Date(market.data.asOf))}
          </p>
        )}
      </div>

      {market.isPending && (
        <div className="space-y-3" aria-busy="true">
          <Skeleton variant="rounded" height={150} />
          <Skeleton variant="rounded" height={320} />
        </div>
      )}

      {market.isError && (
        <Alert
          severity="warning"
          action={
            <Button color="inherit" size="small" onClick={() => void market.refetch()}>
              Tekrar dene
            </Button>
          }
        >
          Piyasa verileri alınamadı: {userMessage(market.error)}
        </Alert>
      )}

      {market.isSuccess && (
        <>
          <FxCarousel quotes={market.data.fx} />
          <Suspense fallback={<Skeleton variant="rounded" height={320} />}>
            <MarketTables
              instruments={market.data.instruments}
              mostActive={market.data.mostActive}
            />
          </Suspense>
        </>
      )}
    </section>
  );
}
