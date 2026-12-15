import { Minus, TrendingDown, TrendingUp } from 'lucide-react';
import { pairLabel, type FxPair } from '../../domain/market';
import { formatDecimal, formatPercent, formatSigned, TREND_CLASS, trendOf } from './format';
import { Sparkline } from './Sparkline';

const TREND_ICON = { up: TrendingUp, down: TrendingDown, flat: Minus } as const;
const TREND_TEXT = { up: 'yükseldi', down: 'düştü', flat: 'değişmedi' } as const;

type Props = { pair: FxPair; selected: boolean; onSelect: () => void };

/**
 * Kur kartı: son kur, önceki yayın gününe göre değişim, 30 günlük mini grafik. Kart bir DÜĞME: seçilince alttaki
 * büyük grafik bu çifti gösterir (`aria-pressed` seçili olanı ekran okuyucuya söyler).
 */
export function FxCard({ pair, selected, onSelect }: Props) {
  const trend = trendOf(pair.changePct);
  const Icon = TREND_ICON[trend];
  const label = pairLabel(pair);
  return (
    <button
      type="button"
      onClick={onSelect}
      aria-pressed={selected}
      className={`card flex h-full w-full flex-col gap-2 py-4 text-left transition-shadow focus-visible:outline-2 focus-visible:outline-offset-2 ${
        selected ? 'ring-2 ring-primary' : 'hover:shadow-md'
      }`}
    >
      <span className="flex items-baseline justify-between gap-2">
        <span className="text-sm font-semibold text-fg">{label}</span>
        <span
          className={`inline-flex items-center gap-1 text-xs font-semibold ${TREND_CLASS[trend]}`}
        >
          <Icon size={14} aria-hidden />
          {formatPercent(pair.changePct)}
        </span>
      </span>
      <span className="text-2xl font-semibold text-fg tabular-nums" data-testid="fx-rate">
        {formatDecimal(pair.rate, 4)}
      </span>
      <span className={`text-xs tabular-nums ${TREND_CLASS[trend]}`}>
        {formatSigned(pair.change, 4)}
        <span className="sr-only">, önceki güne göre {TREND_TEXT[trend]}</span>
      </span>
      <Sparkline values={pair.history.map((p) => p.rate)} trend={trend} />
    </button>
  );
}
