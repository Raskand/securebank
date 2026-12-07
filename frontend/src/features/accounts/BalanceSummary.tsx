import Skeleton from '@mui/material/Skeleton';
import type { AccountSummary } from '../../domain/account';
import { formatMoney } from '../../domain/money';
import { CURRENCY_LABEL } from './currency';
import { CurrencyIcon } from './CurrencyIcon';

type Props = { summary: readonly AccountSummary[] | undefined; loading: boolean };

/**
 * Para birimi bazında toplam bakiye: responsive grid (mobil 1, tablet 2, masaüstü 3 sütun).
 * Toplamı backend hesaplar; farklı para birimleri toplanmaz (₺ + $ anlamsız).
 */
export function BalanceSummary({ summary, loading }: Props) {
  if (loading) {
    return (
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3" aria-busy="true">
        {[1, 2, 3].map((i) => (
          <Skeleton key={i} variant="rounded" height={76} />
        ))}
      </div>
    );
  }
  if (!summary || summary.length === 0) return null;

  return (
    <ul
      className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3"
      aria-label="Para birimi bazında toplam bakiye"
    >
      {summary.map((s) => (
        <li key={s.currency} className="card flex items-center gap-3 py-3">
          <CurrencyIcon currency={s.currency} size="sm" />
          <div className="min-w-0">
            <p className="text-xs font-medium text-fg-muted">
              {CURRENCY_LABEL[s.currency]} · {s.accountCount} hesap
            </p>
            <p className="text-lg font-semibold text-fg tabular-nums">{formatMoney(s.total)}</p>
          </div>
        </li>
      ))}
    </ul>
  );
}
