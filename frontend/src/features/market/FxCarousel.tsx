import IconButton from '@mui/material/IconButton';
import useMediaQuery from '@mui/material/useMediaQuery';
import { ChevronLeft, ChevronRight, Pause, Play } from 'lucide-react';
import { useEffect, useRef, useState, type KeyboardEvent, type PointerEvent } from 'react';
import { pairLabel, type FxPair } from '../../domain/market';
import { FxCard } from './FxCard';

/** Otomatik geçiş aralığı: her 5 sn'de bir kart kayar. */
export const AUTOPLAY_MS = 5000;
const SWIPE_PX = 40;

type Props = {
  pairs: readonly FxPair[];
  selected: FxPair | undefined;
  onSelect: (pair: FxPair) => void;
};

/**
 * Kur kartları slider'ı. Her 5 sn'de bir kart kayar; sona gelince başa sarar. Elle: oklar, konum noktaları, klavye
 * (← →) ve dokunmatikte kaydırma. Ekranda aynı anda 1/2/3/5 kart (genişliğe göre).
 *
 * Erişilebilirlik (WAI-ARIA carousel deseni + WCAG 2.2.2 "Durdur, Duraklat, Gizle"):
 * - Kendiliğinden hareket eden içerik için görünür bir Durdur/Oynat düğmesi var.
 * - Fare kartların üstündeyken ya da klavye odağı içerideyken döngü durur: tıklamak üzereyken kart kaymasın.
 * - İşletim sisteminde "hareketi azalt" açıksa otomatik döngü hiç başlamaz (elle kontrol yine çalışır).
 * - Ekran dışındaki kartlar `inert`: Tab ile görünmeyen karta gidilmez, ekran okuyucu okumaz.
 * - Otomatik dönerken canlı bölge kapalı (her 5 sn'de okuma yapmasın), elle değişince "polite".
 *
 * Kart seçimi (alttaki büyük grafik) kaymadan bağımsız: döngü seçili çifti değiştirmez.
 */
export function FxCarousel({ pairs, selected, onSelect }: Props) {
  const sm = useMediaQuery('(min-width: 640px)');
  const md = useMediaQuery('(min-width: 768px)');
  const xl = useMediaQuery('(min-width: 1280px)');
  const reducedMotion = useMediaQuery('(prefers-reduced-motion: reduce)');
  const perView = Math.min(xl ? 5 : md ? 3 : sm ? 2 : 1, pairs.length);
  const positions = Math.max(pairs.length - perView + 1, 1);

  const [requested, setRequested] = useState(0);
  const index = Math.min(requested, positions - 1); // ekran genişleyince geçersiz konumda kalmasın
  const [playing, setPlaying] = useState(true);
  const [hovered, setHovered] = useState(false);
  const [focused, setFocused] = useState(false);
  const [manual, setManual] = useState(false);
  const autoplay = playing && !hovered && !focused && !reducedMotion && positions > 1;

  const go = (next: number) => {
    setRequested(((next % positions) + positions) % positions); // sondan başa, baştan sona sarar
    setManual(true);
  };

  useEffect(() => {
    if (!autoplay) return;
    const id = window.setInterval(() => {
      setRequested((i) => (Math.min(i, positions - 1) + 1) % positions);
      setManual(false);
    }, AUTOPLAY_MS);
    return () => {
      window.clearInterval(id);
    };
  }, [autoplay, positions]);

  const swipeStart = useRef<number | null>(null);
  const onPointerDown = (e: PointerEvent) => {
    swipeStart.current = e.clientX;
  };
  const onPointerUp = (e: PointerEvent) => {
    if (swipeStart.current === null) return;
    const dx = e.clientX - swipeStart.current;
    swipeStart.current = null;
    if (Math.abs(dx) >= SWIPE_PX) go(index + (dx < 0 ? 1 : -1));
  };
  const onKeyDown = (e: KeyboardEvent) => {
    if (e.key === 'ArrowRight') {
      e.preventDefault();
      go(index + 1);
    } else if (e.key === 'ArrowLeft') {
      e.preventDefault();
      go(index - 1);
    }
  };

  return (
    <section
      aria-roledescription="carousel"
      aria-label="Döviz kurları"
      className="space-y-3"
      onMouseEnter={() => {
        setHovered(true);
      }}
      onMouseLeave={() => {
        setHovered(false);
      }}
      onFocus={() => {
        setFocused(true);
      }}
      onBlur={(e) => {
        if (!e.currentTarget.contains(e.relatedTarget)) setFocused(false);
      }}
      onKeyDown={onKeyDown}
    >
      {/* -mx-1.5: kartların iç boşluğu (px-1.5) dengelenir; py: seçili kartın halkası kesilmesin */}
      <div
        className="-mx-1.5 overflow-hidden py-1"
        onPointerDown={onPointerDown}
        onPointerUp={onPointerUp}
        style={{ touchAction: 'pan-y' }}
      >
        <div
          className="flex transition-transform duration-500 ease-out motion-reduce:transition-none"
          style={{ transform: `translateX(-${String((index * 100) / perView)}%)` }}
          aria-live={autoplay || !manual ? 'off' : 'polite'}
          data-testid="fx-track"
          data-index={index}
        >
          {pairs.map((pair, i) => {
            const visible = i >= index && i < index + perView;
            return (
              <div
                key={pairLabel(pair)}
                role="group"
                aria-roledescription="slide"
                aria-label={`${String(i + 1)} / ${String(pairs.length)}: ${pairLabel(pair)}`}
                className="shrink-0 px-1.5"
                style={{ width: `${String(100 / perView)}%` }}
                inert={!visible}
                aria-hidden={!visible}
              >
                <FxCard
                  pair={pair}
                  selected={pair === selected}
                  onSelect={() => {
                    onSelect(pair);
                  }}
                />
              </div>
            );
          })}
        </div>
      </div>

      {positions > 1 && (
        <div className="flex items-center justify-center gap-2">
          <IconButton
            size="small"
            onClick={() => {
              setPlaying((p) => !p);
            }}
            aria-label={playing ? 'Döngüyü durdur' : 'Döngüyü başlat'}
          >
            {playing ? <Pause size={16} aria-hidden /> : <Play size={16} aria-hidden />}
          </IconButton>
          <IconButton
            size="small"
            onClick={() => {
              go(index - 1);
            }}
            aria-label="Önceki kur"
          >
            <ChevronLeft size={18} aria-hidden />
          </IconButton>
          <div className="flex items-center" role="group" aria-label="Konum seç">
            {Array.from({ length: positions }, (_, i) => (
              // Gün 14 (Lighthouse "target-size"): görünen nokta 8px, dokunma alanı 24×24px (WCAG 2.5.8)
              <button
                key={i}
                type="button"
                onClick={() => {
                  go(i);
                }}
                aria-label={`${String(i + 1)}. konuma git`}
                aria-current={i === index ? 'true' : undefined}
                className="group flex h-6 min-w-6 items-center justify-center"
              >
                <span
                  aria-hidden
                  className={`block h-2 rounded-full transition-all ${
                    i === index ? 'w-6 bg-primary' : 'w-2 bg-fg-muted/40 group-hover:bg-fg-muted'
                  }`}
                />
              </button>
            ))}
          </div>
          <IconButton
            size="small"
            onClick={() => {
              go(index + 1);
            }}
            aria-label="Sonraki kur"
          >
            <ChevronRight size={18} aria-hidden />
          </IconButton>
        </div>
      )}
    </section>
  );
}
