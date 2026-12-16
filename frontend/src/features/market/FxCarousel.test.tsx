import { act, fireEvent, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { FxBoardSchema, pairLabel, type FxPair } from '../../domain/market';
import { buildFxBoard } from '../../mocks/market';
import { AUTOPLAY_MS, FxCarousel } from './FxCarousel';

// jsdom'da matchMedia eşleşmez: useMediaQuery false → ekranda 1 kart, 12 konum
const { pairs } = FxBoardSchema.parse(buildFxBoard());
const track = () => screen.getByTestId('fx-track');
const slides = () =>
  screen
    .getAllByRole('group', { hidden: true })
    .filter((g) => g.getAttribute('aria-roledescription') === 'slide');
const visibleSlides = () => slides().filter((g) => g.getAttribute('aria-hidden') !== 'true');

/** Seçimi gerçek ekrandaki gibi tutan sarmalayıcı */
function Harness() {
  const [selected, setSelected] = useState<FxPair | undefined>(pairs[0]);
  return (
    <>
      <FxCarousel pairs={pairs} selected={selected} onSelect={setSelected} />
      <output data-testid="selected">{selected ? pairLabel(selected) : ''}</output>
    </>
  );
}

afterEach(() => {
  vi.useRealTimers();
});

describe('FxCarousel', () => {
  it('12 kart; görünmeyenler inert (Tab ile gidilmez, ekran okuyucu okumaz)', () => {
    render(<Harness />);
    expect(slides().map((s) => s.getAttribute('aria-label'))).toEqual(
      pairs.map((p, i) => `${String(i + 1)} / 12: ${pairLabel(p)}`),
    );
    expect(slides()[1]).toHaveAttribute('inert');
    expect(visibleSlides()).toHaveLength(1);
  });

  it('her 5 sn’de bir sonraki karta geçer, sondan başa sarar; seçimi değiştirmez', () => {
    vi.useFakeTimers();
    render(<Harness />);

    act(() => void vi.advanceTimersByTime(AUTOPLAY_MS - 1));
    expect(track()).toHaveAttribute('data-index', '0');
    act(() => void vi.advanceTimersByTime(1));
    expect(track()).toHaveAttribute('data-index', '1');
    expect(visibleSlides()[0]).toHaveAccessibleName('2 / 12: EUR/TRY');

    act(() => void vi.advanceTimersByTime(AUTOPLAY_MS * 11));
    expect(track()).toHaveAttribute('data-index', '0'); // 12. konumdan sonra başa
    expect(screen.getByTestId('selected')).toHaveTextContent('USD/TRY');
  });

  it('elle: oklar, noktalar ve klavye; geri giderken baştan sona sarar', async () => {
    const user = userEvent.setup();
    render(<Harness />);

    await user.click(screen.getByRole('button', { name: 'Sonraki kur' }));
    expect(track()).toHaveAttribute('data-index', '1');
    expect(screen.getByRole('button', { name: '2. konuma git' })).toHaveAttribute(
      'aria-current',
      'true',
    );

    await user.click(screen.getByRole('button', { name: '6. konuma git' }));
    expect(visibleSlides()[0]).toHaveAccessibleName('6 / 12: JPY/TRY');

    fireEvent.keyDown(track(), { key: 'ArrowRight' });
    expect(track()).toHaveAttribute('data-index', '6');
    fireEvent.keyDown(track(), { key: 'ArrowLeft' });
    expect(track()).toHaveAttribute('data-index', '5');

    await user.click(screen.getByRole('button', { name: '1. konuma git' }));
    await user.click(screen.getByRole('button', { name: 'Önceki kur' }));
    expect(track()).toHaveAttribute('data-index', '11');
  });

  it('görünen kart tıklanınca seçilir', async () => {
    const user = userEvent.setup();
    render(<Harness />);
    await user.click(screen.getByRole('button', { name: '3. konuma git' }));
    const visible = visibleSlides()[0];
    if (!visible) throw new Error('görünen kart yok');
    await user.click(within(visible).getByRole('button'));
    expect(screen.getByTestId('selected')).toHaveTextContent('GBP/TRY');
  });

  it('Durdur düğmesi döngüyü durdurur, tekrar basınca devam eder (WCAG 2.2.2)', () => {
    vi.useFakeTimers();
    render(<Harness />);

    fireEvent.click(screen.getByRole('button', { name: 'Döngüyü durdur' }));
    act(() => void vi.advanceTimersByTime(AUTOPLAY_MS * 3));
    expect(track()).toHaveAttribute('data-index', '0');

    fireEvent.click(screen.getByRole('button', { name: 'Döngüyü başlat' }));
    act(() => void vi.advanceTimersByTime(AUTOPLAY_MS));
    expect(track()).toHaveAttribute('data-index', '1');
  });

  it('fare üstündeyken döngü durur (tıklamak üzereyken kart kaymaz), çıkınca devam eder', () => {
    vi.useFakeTimers();
    render(<Harness />);
    const region = screen.getByRole('region', { name: 'Döviz kurları' });

    fireEvent.mouseEnter(region);
    act(() => void vi.advanceTimersByTime(AUTOPLAY_MS * 2));
    expect(track()).toHaveAttribute('data-index', '0');

    fireEvent.mouseLeave(region);
    act(() => void vi.advanceTimersByTime(AUTOPLAY_MS));
    expect(track()).toHaveAttribute('data-index', '1');
  });

  it('dokunmatik kaydırma: sola kaydırınca sonraki, eşik altı sayılmaz', () => {
    render(<Harness />);
    const viewport = track().parentElement;
    if (!viewport) throw new Error('viewport yok');

    fireEvent.pointerDown(viewport, { clientX: 200 });
    fireEvent.pointerUp(viewport, { clientX: 100 });
    expect(track()).toHaveAttribute('data-index', '1');

    fireEvent.pointerDown(viewport, { clientX: 100 });
    fireEvent.pointerUp(viewport, { clientX: 90 });
    expect(track()).toHaveAttribute('data-index', '1');
  });
});
