import { TrendingDown, TrendingUp, Minus } from 'lucide-react';
import { pairLabel, type FxQuote } from '../../domain/market';
import { formatDecimal, formatPercent, TREND_CLASS, trendOf } from './format';
import { Sparkline } from './Sparkline';

const TREND_ICON = { up: TrendingUp, down: TrendingDown, flat: Minus } as const;
const TREND_TEXT = { up: 'arttı', down: 'azaldı', flat: 'değişmedi' } as const;

export function FxCard({ quote }: { quote: FxQuote }) {
  const trend = trendOf(quote.changePct);
  const Icon = TREND_ICON[trend];
  const label = pairLabel(quote);
  return (
    <article className="card flex h-full flex-col gap-2 py-4" aria-label={label}>
      <div className="flex items-baseline justify-between gap-2">
        <h3 className="text-sm font-semibold text-fg">{label}</h3>
        <span
          className={`inline-flex items-center gap-1 text-xs font-semibold ${TREND_CLASS[trend]}`}
        >
          <Icon size={14} aria-hidden />
          {formatPercent(quote.changePct)}
          <span className="sr-only">, son 24 saatte {TREND_TEXT[trend]}</span>
        </span>
      </div>
      <p className="text-2xl font-semibold text-fg tabular-nums" data-testid="fx-rate">
        {formatDecimal(quote.rate, 4)}
      </p>
      <Sparkline values={quote.history} trend={trend} />
    </article>
  );
}
