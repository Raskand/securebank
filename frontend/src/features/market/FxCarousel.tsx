import IconButton from '@mui/material/IconButton';
import Tooltip from '@mui/material/Tooltip';
import useMediaQuery from '@mui/material/useMediaQuery';
import { ChevronLeft, ChevronRight, Pause, Play } from 'lucide-react';
import { useEffect, useRef, useState, type KeyboardEvent, type PointerEvent } from 'react';
import { pairLabel, type FxQuote } from '../../domain/market';
import { FxCard } from './FxCard';

export const AUTOPLAY_MS = 4000;
const SWIPE_PX = 40;

type Props = { quotes: readonly FxQuote[] };

/**
 * Döner kur kartları (banner). Elle de kontrol edilir: oklar, noktalar, klavye (← →), dokunmatikte kaydırma.
 *
 * Erişilebilirlik (WAI-ARIA carousel deseni + WCAG 2.2.2 "Durdur, Duraklat, Gizle"):
 * - Kendiliğinden hareket eden içerik için görünür bir Durdur/Oynat düğmesi var.
 * - Fare kartların üstündeyken ya da klavye odağı içerideyken döngü durur (okurken kayıp gitmesin).
 * - İşletim sisteminde "hareketi azalt" açıksa otomatik döngü hiç başlamaz.
 * - Ekran dışındaki kartlar `inert`: Tab ile görünmeyen karta gidilmez, ekran okuyucu okumaz.
 * - Otomatik dönerken canlı bölge kapalı (her 4 sn'de okuma yapmasın), elle değişince "polite".
 */
export function FxCarousel({ quotes }: Props) {
  const sm = useMediaQuery('(min-width: 640px)');
  const lg = useMediaQuery('(min-width: 1024px)');
  const reducedMotion = useMediaQuery('(prefers-reduced-motion: reduce)');
  const perView = Math.min(lg ? 3 : sm ? 2 : 1, quotes.length);
  const positions = Math.max(quotes.length - perView + 1, 1);

  const [requested, setRequested] = useState(0);
  const index = Math.min(requested, positions - 1); // ekran daralınca geçersiz konuma düşmesin
  const [playing, setPlaying] = useState(true);
  const [hovered, setHovered] = useState(false);
  const [focused, setFocused] = useState(false);
  const [manual, setManual] = useState(false);
  const autoplay = playing && !hovered && !focused && !reducedMotion && positions > 1;

  const go = (next: number, byUser: boolean) => {
    setRequested(((next % positions) + positions) % positions); // sondan başa, baştan sona sarar
    if (byUser) setManual(true);
  };

  useEffect(() => {
    if (!autoplay) return;
    const id = window.setInterval(() => {
      setRequested((i) => (Math.min(i, positions - 1) + 1) % positions);
      setManual(false);
    }, AUTOPLAY_MS);
    return () => window.clearInterval(id);
  }, [autoplay, positions]);

  const swipeStart = useRef<number | null>(null);
  const onPointerDown = (e: PointerEvent) => {
    swipeStart.current = e.clientX;
  };
  const onPointerUp = (e: PointerEvent) => {
    if (swipeStart.current === null) return;
    const dx = e.clientX - swipeStart.current;
    swipeStart.current = null;
    if (Math.abs(dx) >= SWIPE_PX) go(index + (dx < 0 ? 1 : -1), true);
  };
  const onKeyDown = (e: KeyboardEvent) => {
    if (e.key === 'ArrowRight') {
      e.preventDefault();
      go(index + 1, true);
    } else if (e.key === 'ArrowLeft') {
      e.preventDefault();
      go(index - 1, true);
    }
  };

  return (
    <section
      aria-roledescription="carousel"
      aria-label="Döviz kurları"
      className="space-y-3"
      onMouseEnter={() => setHovered(true)}
      onMouseLeave={() => setHovered(false)}
      onFocus={() => setFocused(true)}
      onBlur={(e) => {
        if (!e.currentTarget.contains(e.relatedTarget)) setFocused(false);
      }}
      onKeyDown={onKeyDown}
    >
      {/* -mx-1.5: kartların iç boşluğu (px-1.5) dengelenir, kenarlar alttaki tabloyla hizalı */}
      <div
        className="-mx-1.5 overflow-hidden"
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
          {quotes.map((q, i) => {
            const visible = i >= index && i < index + perView;
            return (
              <div
                key={pairLabel(q)}
                role="group"
                aria-roledescription="slide"
                aria-label={`${String(i + 1)} / ${String(quotes.length)}: ${pairLabel(q)}`}
                className="shrink-0 px-1.5"
                style={{ width: `${String(100 / perView)}%` }}
                inert={!visible}
                aria-hidden={!visible}
              >
                <FxCard quote={q} />
              </div>
            );
          })}
        </div>
      </div>

      {positions > 1 && (
        <div className="flex items-center justify-center gap-2">
          <Tooltip title={autoplay || playing ? 'Döngüyü durdur' : 'Döngüyü başlat'}>
            <IconButton
              size="small"
              onClick={() => setPlaying((p) => !p)}
              aria-label={playing ? 'Döngüyü durdur' : 'Döngüyü başlat'}
              aria-pressed={!playing}
            >
              {playing ? <Pause size={16} aria-hidden /> : <Play size={16} aria-hidden />}
            </IconButton>
          </Tooltip>
          <IconButton size="small" onClick={() => go(index - 1, true)} aria-label="Önceki kurlar">
            <ChevronLeft size={18} aria-hidden />
          </IconButton>
          <div className="flex items-center gap-1.5" role="group" aria-label="Konum seç">
            {Array.from({ length: positions }, (_, i) => (
              <button
                key={i}
                type="button"
                onClick={() => go(i, true)}
                aria-label={`${String(i + 1)}. konuma git`}
                aria-current={i === index ? 'true' : undefined}
                className={`h-2 rounded-full transition-all ${
                  i === index ? 'w-6 bg-primary' : 'w-2 bg-fg-muted/40 hover:bg-fg-muted'
                }`}
              />
            ))}
          </div>
          <IconButton size="small" onClick={() => go(index + 1, true)} aria-label="Sonraki kurlar">
            <ChevronRight size={18} aria-hidden />
          </IconButton>
        </div>
      )}
    </section>
  );
}
