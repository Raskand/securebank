import Alert from '@mui/material/Alert';
import { ArrowRightLeft } from 'lucide-react';
import type { Account } from '../../domain/account';
import { formatMoney } from '../../domain/money';
import type { useFxPreview } from './useFxPreview';

const rateFormat = new Intl.NumberFormat('tr-TR', { maximumFractionDigits: 4 });
const dateFormat = new Intl.DateTimeFormat('tr-TR', { dateStyle: 'medium', timeZone: 'UTC' });

/**
 * Gün 17: kendi döviz hesabıma transferde kur ve karşı tutar önizlemesi. Hesap backend'de (SOAP kur servisi,
 * BigDecimal, aşağı yuvarlama); burada sadece gösterilir, kurla çarpma yapılmaz. Kur arada değişirse transfer 409 ile
 * durur (beklenen kur istekte). Tutar yazılırken 400 ms durunca sorulur.
 */
export function FxPreview({
  from,
  to,
  preview,
}: {
  from: Account;
  to: Account;
  preview: ReturnType<typeof useFxPreview>;
}) {
  const { quote, amount } = preview;

  if (quote.isError) {
    return (
      <Alert severity="warning">
        Şu an {from.currency}/{to.currency} kuru alınamıyor. Döviz transferi biraz sonra
        yapılabilir.
      </Alert>
    );
  }

  return (
    <section
      aria-label="Döviz önizlemesi"
      aria-live="polite"
      className="border-border bg-surface-muted rounded-lg border p-4 text-sm"
    >
      <p className="flex items-center gap-2 font-medium text-fg">
        <ArrowRightLeft size={16} aria-hidden />
        Kendi {to.currency} hesabına döviz transferi
      </p>
      {quote.data ? (
        <>
          <p className="mt-2 text-fg-muted">
            1 {quote.data.from} = {rateFormat.format(quote.data.rate as `${number}`)}{' '}
            {quote.data.to}
            <span className="ml-2 text-xs">
              (kur tarihi {dateFormat.format(new Date(quote.data.rateDate))})
            </span>
          </p>
          {quote.data.converted && quote.data.amount?.amount === amount && (
            <p className="mt-1 text-base text-fg">
              Hesabına geçecek tutar: <strong>{formatMoney(quote.data.converted)}</strong>
            </p>
          )}
        </>
      ) : (
        <p className="mt-2 text-fg-muted">Güncel kur alınıyor…</p>
      )}
    </section>
  );
}
