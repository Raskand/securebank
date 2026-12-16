import { useEffect, useId, useRef, useState, type PointerEvent } from 'react';
import { pairLabel, type FxPair } from '../../domain/market';
import {
  formatDecimal,
  formatLongDate,
  formatPercent,
  formatShortDate,
  TREND_CLASS,
  TREND_STROKE,
  trendOf,
} from './format';

const DEFAULT_WIDTH = 720;
const PAD = { top: 16, right: 16, bottom: 28, left: 64 };

/**
 * Grafiğin gerçek piksel genişliği. viewBox sabit (720) olsaydı dar ekranda SVG küçülürken yazılar da 11px'ten ~5px'e
 * küçülürdü; genişliği ölçüp viewBox'ı ona eşitlemek yazıları her ekranda aynı boyutta tutar.
 */
function useWidth<T extends Element>() {
  const ref = useRef<T>(null);
  const [width, setWidth] = useState(DEFAULT_WIDTH);
  useEffect(() => {
    const el = ref.current;
    if (!el || typeof ResizeObserver === 'undefined') return;
    const observer = new ResizeObserver(([entry]) => {
      const measured = Math.round(entry?.contentRect.width ?? 0);
      if (measured > 0) setWidth(measured);
    });
    observer.observe(el);
    return () => {
      observer.disconnect();
    };
  }, []);
  return [ref, width] as const;
}
const TICKS = 4;

/**
 * Seçili kur çiftinin son 30 günlük grafiği (SVG, bağımlılıksız). Fare/dokunma ile üzerinde gezilince o günün kuru
 * gösterilir. `Number()` sadece çizim geometrisi için; ekrandaki tüm sayılar backend'in string değerlerinden
 * biçimlendirilir.
 *
 * Erişilebilirlik: grafik `role="img"` + özet etiketi; aynı veri ekran okuyuculara gizli bir tabloyla da sunulur
 * (grafiği "göremeyen" kullanıcı da günlük değerlere ulaşır).
 */
export function FxChart({ pair }: { pair: FxPair }) {
  const gradientId = useId();
  const [hover, setHover] = useState<number | null>(null);
  const [boxRef, measured] = useWidth<HTMLDivElement>();
  const W = Math.max(280, measured);
  const H = W < 500 ? 200 : 240;
  const points = pair.history;
  const label = pairLabel(pair);
  const trend = trendOf(pair.changePct);

  if (points.length < 2) {
    return <p className="text-sm text-fg-muted">{label} için grafik verisi henüz yok.</p>;
  }

  const first = points[0];
  const last = points.at(-1);
  const values = points.map((p) => Number(p.rate));
  const min = Math.min(...values);
  const max = Math.max(...values);
  const span = max - min || max * 0.01 || 1;
  const lo = min - span * 0.1;
  const hi = max + span * 0.1;
  const innerW = W - PAD.left - PAD.right;
  const innerH = H - PAD.top - PAD.bottom;
  const x = (i: number) => PAD.left + (innerW * i) / (points.length - 1);
  const y = (v: number) => PAD.top + innerH * (1 - (v - lo) / (hi - lo));
  const line = values.map((v, i) => `${x(i).toFixed(1)},${y(v).toFixed(1)}`).join(' ');
  const baseline = String(PAD.top + innerH);
  const area = `${x(0).toFixed(1)},${baseline} ${line} ${x(points.length - 1).toFixed(1)},${baseline}`;
  const color = TREND_STROKE[trend];
  // Eksen etiketleri: uçlar arası eşit aralık. Gösterim için 4 haneye yuvarlanır (değer backend'den değil, ölçek)
  const ticks = Array.from({ length: TICKS }, (_, i) => lo + ((hi - lo) * i) / (TICKS - 1));
  const active = hover === null ? null : points[hover];

  const onPointer = (e: PointerEvent<SVGSVGElement>) => {
    const rect = e.currentTarget.getBoundingClientRect();
    if (rect.width === 0) return;
    const px = ((e.clientX - rect.left) / rect.width) * W;
    const i = Math.round(((px - PAD.left) / innerW) * (points.length - 1));
    setHover(Math.min(points.length - 1, Math.max(0, i)));
  };

  return (
    <figure className="card space-y-3" aria-labelledby={`${gradientId}-title`}>
      <figcaption className="flex flex-wrap items-baseline justify-between gap-2">
        <span id={`${gradientId}-title`} className="text-sm font-semibold text-fg">
          {label} · son {points.length} iş günü
        </span>
        <span className="text-sm text-fg tabular-nums" aria-live="polite">
          {active ? (
            <>
              {formatLongDate(active.date)}:{' '}
              <span className="font-semibold">{formatDecimal(active.rate, 4)}</span>
            </>
          ) : (
            <>
              {first && formatShortDate(first.date)} – {last && formatShortDate(last.date)}:{' '}
              <span className={`font-semibold ${TREND_CLASS[trend]}`}>
                {formatPercent(pair.changePct)}
              </span>{' '}
              <span className="text-fg-muted">(son gün)</span>
            </>
          )}
        </span>
      </figcaption>
      <div ref={boxRef}>
        <svg
          viewBox={`0 0 ${String(W)} ${String(H)}`}
          className="h-auto w-full touch-none select-none"
          role="img"
          aria-label={`${label} kuru, ${first ? formatLongDate(first.date) : ''} ile ${
            last ? formatLongDate(last.date) : ''
          } arası; en düşük ${formatDecimal(String(min), 4)}, en yüksek ${formatDecimal(String(max), 4)}`}
          data-testid="fx-chart"
          onPointerMove={onPointer}
          onPointerDown={onPointer}
          onPointerLeave={() => {
            setHover(null);
          }}
        >
          <defs>
            <linearGradient id={gradientId} x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stopColor={color} stopOpacity={0.2} />
              <stop offset="100%" stopColor={color} stopOpacity={0} />
            </linearGradient>
          </defs>
          {ticks.map((t) => (
            <g key={t}>
              <line
                x1={PAD.left}
                x2={W - PAD.right}
                y1={y(t)}
                y2={y(t)}
                stroke="currentColor"
                className="text-divider"
                strokeDasharray="3 4"
              />
              <text
                x={PAD.left - 8}
                y={y(t)}
                textAnchor="end"
                dominantBaseline="middle"
                className="fill-fg-muted text-[11px] tabular-nums"
              >
                {formatDecimal(t.toFixed(4), 4)}
              </text>
            </g>
          ))}
          {[0, Math.floor((points.length - 1) / 2), points.length - 1].map((i) => {
            const point = points[i];
            return point ? (
              <text
                key={i}
                x={x(i)}
                y={H - 8}
                textAnchor={i === 0 ? 'start' : i === points.length - 1 ? 'end' : 'middle'}
                className="fill-fg-muted text-[11px]"
              >
                {formatShortDate(point.date)}
              </text>
            ) : null;
          })}
          <polygon points={area} fill={`url(#${gradientId})`} />
          <polyline
            points={line}
            fill="none"
            stroke={color}
            strokeWidth={2}
            strokeLinejoin="round"
            strokeLinecap="round"
          />
          {hover !== null && (
            <g>
              <line
                x1={x(hover)}
                x2={x(hover)}
                y1={PAD.top}
                y2={PAD.top + innerH}
                stroke="currentColor"
                className="text-fg-muted"
              />
              <circle cx={x(hover)} cy={y(values[hover] ?? 0)} r={4} fill={color} />
            </g>
          )}
          {hover === null && (
            <circle cx={x(points.length - 1)} cy={y(values.at(-1) ?? 0)} r={4} fill={color} />
          )}
        </svg>
      </div>
      <table className="sr-only">
        <caption>{label} günlük kurlar</caption>
        <thead>
          <tr>
            <th scope="col">Tarih</th>
            <th scope="col">Kur</th>
          </tr>
        </thead>
        <tbody>
          {points.map((p) => (
            <tr key={p.date}>
              <td>{formatLongDate(p.date)}</td>
              <td>{formatDecimal(p.rate, 4)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </figure>
  );
}
