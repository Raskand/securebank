import { useId } from 'react';
import type { Trend } from './format';

type Props = { values: readonly string[]; trend: Trend; width?: number; height?: number };

const STROKE: Record<Trend, string> = { up: '#047857', down: '#b91c1c', flat: '#64748b' };

/**
 * Küçük trend grafiği (SVG, bağımlılıksız). `Number()` burada SADECE çizim geometrisi için: ekranda gösterilen değer
 * değil, aritmetik sonucu kullanıcıya dönmüyor. Erişilebilirlik: grafik dekoratif (aria-hidden), anlamı kartın metni
 * ("+%0,43") taşıyor.
 */
export function Sparkline({ values, trend, width = 160, height = 40 }: Props) {
  const gradientId = useId();
  const points = values.map(Number);
  const min = Math.min(...points);
  const max = Math.max(...points);
  const span = max - min || 1;
  const pad = 2;
  const stepX = (width - pad * 2) / Math.max(points.length - 1, 1);
  const coords = points.map((p, i) => {
    const x = pad + i * stepX;
    const y = pad + (height - pad * 2) * (1 - (p - min) / span);
    return `${x.toFixed(1)},${y.toFixed(1)}`;
  });
  const line = coords.join(' ');
  const bottom = String(height - pad);
  const area = `${String(pad)},${bottom} ${line} ${(width - pad).toFixed(1)},${bottom}`;
  const color = STROKE[trend];

  return (
    <svg
      width="100%"
      height={height}
      viewBox={`0 0 ${String(width)} ${String(height)}`}
      preserveAspectRatio="none"
      aria-hidden
      data-testid="sparkline"
      data-trend={trend}
    >
      <defs>
        <linearGradient id={gradientId} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor={color} stopOpacity={0.25} />
          <stop offset="100%" stopColor={color} stopOpacity={0} />
        </linearGradient>
      </defs>
      <polygon points={area} fill={`url(#${gradientId})`} />
      <polyline
        points={line}
        fill="none"
        stroke={color}
        strokeWidth={1.75}
        strokeLinejoin="round"
        strokeLinecap="round"
        vectorEffect="non-scaling-stroke"
      />
    </svg>
  );
}
