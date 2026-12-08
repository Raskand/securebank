import { act, fireEvent, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { MarketOverviewSchema } from '../../domain/market';
import { seedMarket } from '../../mocks/market';
import { AUTOPLAY_MS, FxCarousel } from './FxCarousel';

// jsdom'da matchMedia yok: useMediaQuery false döner → ekranda 1 kart, 6 konum
const { fx } = MarketOverviewSchema.parse(seedMarket);
const track = () => screen.getByTestId('fx-track');
const visibleSlides = () =>
  screen
    .getAllByRole('group', { hidden: true })
    .filter(
      (g) =>
        g.getAttribute('aria-roledescription') === 'slide' &&
        g.getAttribute('aria-hidden') !== 'true',
    );

/** Dizi elemanı; yoksa test anlamlı bir mesajla düşer (non-null `!` yerine). */
function nth<T>(items: readonly T[], i: number): T {
  const item = items[i];
  if (item === undefined) throw new Error(`${String(i)}. eleman yok`);
  return item;
}

afterEach(() => {
  vi.useRealTimers();
});

describe('FxCarousel', () => {
  it('6 kur kartı, her birinde kur, yüzde ve trend grafiği; görünmeyenler inert', () => {
    render(<FxCarousel quotes={fx} />);

    const slides = screen
      .getAllByRole('group', { hidden: true })
      .filter((g) => g.getAttribute('aria-roledescription') === 'slide');
    expect(slides.map((s) => s.getAttribute('aria-label'))).toEqual([
      '1 / 6: USD/TRY',
      '2 / 6: EUR/TRY',
      '3 / 6: USD/EUR',
      '4 / 6: USD/CNY',
      '5 / 6: EUR/CNY',
      '6 / 6: TRY/CNY',
    ]);
    expect(within(nth(slides, 0)).getByTestId('fx-rate')).toHaveTextContent('42,8512');
    expect(within(nth(slides, 0)).getByTestId('sparkline')).toHaveAttribute('data-trend', 'up');
    expect(within(nth(slides, 2)).getByTestId('sparkline')).toHaveAttribute('data-trend', 'down');
    expect(slides[1]).toHaveAttribute('inert');
    expect(visibleSlides()).toHaveLength(1);
  });

  it('kendiliğinden döner ve sondan başa sarar', () => {
    vi.useFakeTimers();
    render(<FxCarousel quotes={fx} />);

    act(() => void vi.advanceTimersByTime(AUTOPLAY_MS));
    expect(track()).toHaveAttribute('data-index', '1');
    act(() => void vi.advanceTimersByTime(AUTOPLAY_MS * 5));
    expect(track()).toHaveAttribute('data-index', '0'); // 6. konumdan sonra başa
  });

  it('elle: oklar, noktalar ve klavye; sola giderken baştan sona sarar', async () => {
    const user = userEvent.setup();
    render(<FxCarousel quotes={fx} />);

    await user.click(screen.getByRole('button', { name: 'Sonraki kurlar' }));
    expect(track()).toHaveAttribute('data-index', '1');
    expect(screen.getByRole('button', { name: '2. konuma git' })).toHaveAttribute(
      'aria-current',
      'true',
    );

    await user.click(screen.getByRole('button', { name: '5. konuma git' }));
    expect(track()).toHaveAttribute('data-index', '4');
    expect(visibleSlides()[0]).toHaveAccessibleName('5 / 6: EUR/CNY');

    fireEvent.keyDown(track(), { key: 'ArrowRight' });
    expect(track()).toHaveAttribute('data-index', '5');

    await user.click(screen.getByRole('button', { name: '1. konuma git' }));
    await user.click(screen.getByRole('button', { name: 'Önceki kurlar' }));
    expect(track()).toHaveAttribute('data-index', '5');
  });

  it('Durdur düğmesi döngüyü durdurur, tekrar basınca devam eder (WCAG 2.2.2)', () => {
    vi.useFakeTimers();
    render(<FxCarousel quotes={fx} />);

    fireEvent.click(screen.getByRole('button', { name: 'Döngüyü durdur' }));
    act(() => void vi.advanceTimersByTime(AUTOPLAY_MS * 3));
    expect(track()).toHaveAttribute('data-index', '0');

    fireEvent.click(screen.getByRole('button', { name: 'Döngüyü başlat' }));
    act(() => void vi.advanceTimersByTime(AUTOPLAY_MS));
    expect(track()).toHaveAttribute('data-index', '1');
  });

  it('fare üstündeyken döngü durur (okurken kart kaymaz), çıkınca devam eder', () => {
    vi.useFakeTimers();
    render(<FxCarousel quotes={fx} />);
    const region = screen.getByRole('region', { name: 'Döviz kurları' });

    fireEvent.mouseEnter(region);
    act(() => void vi.advanceTimersByTime(AUTOPLAY_MS * 2));
    expect(track()).toHaveAttribute('data-index', '0');

    fireEvent.mouseLeave(region);
    act(() => void vi.advanceTimersByTime(AUTOPLAY_MS));
    expect(track()).toHaveAttribute('data-index', '1');
  });

  it('dokunmatik kaydırma: sola kaydırınca sonraki', () => {
    render(<FxCarousel quotes={fx} />);
    const viewport = track().parentElement;
    if (!viewport) throw new Error('viewport yok');

    fireEvent.pointerDown(viewport, { clientX: 200 });
    fireEvent.pointerUp(viewport, { clientX: 100 });
    expect(track()).toHaveAttribute('data-index', '1');

    fireEvent.pointerDown(viewport, { clientX: 100 });
    fireEvent.pointerUp(viewport, { clientX: 90 }); // eşik altı: kaydırma sayılmaz
    expect(track()).toHaveAttribute('data-index', '1');
  });
});
