import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../../services/http/errors';
import type { MarketService } from '../../services/market/MarketService';
import { Tokens } from '../../services/tokens';
import { createTestContainer, renderRoute } from '../../test/renderRoute';

const symbolsInOrder = (grid: HTMLElement) =>
  within(grid)
    .getAllByRole('row')
    .slice(1) // başlık satırı
    .map((r) => within(r).getAllByRole('gridcell')[0]?.textContent);

/** jsdom'da matchMedia yok (useMediaQuery → false = dar ekran). Masaüstü genişliğini taklit eder: min-width sorguları eşleşir. */
function desktopViewport() {
  vi.stubGlobal('matchMedia', (query: string) => ({
    matches: query.includes('min-width'),
    media: query,
    onchange: null,
    addEventListener: () => undefined,
    removeEventListener: () => undefined,
    addListener: () => undefined,
    removeListener: () => undefined,
    dispatchEvent: () => false,
  }));
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('Hesaplarım → Piyasalar', () => {
  it('statik açıklama ve sabit toplam kartları yok; Toplam varlıklar altında hesap seçici, altında Piyasalar', async () => {
    renderRoute('/accounts');

    expect(await screen.findByRole('heading', { name: 'Piyasalar' })).toBeInTheDocument();
    expect(screen.queryByText('Hesabını seç; bakiyeni gör, para gönder.')).not.toBeInTheDocument();
    expect(
      screen.queryByRole('list', { name: 'Para birimi bazında toplam bakiye' }),
    ).not.toBeInTheDocument();
    const totals = screen.getByRole('region', { name: 'Toplam varlıklar' });
    expect(
      await within(totals).findByRole('button', { name: /Hesap seç: TRY hesabı/ }),
    ).toBeInTheDocument();
    expect(screen.getByRole('region', { name: 'Döviz kurları' })).toBeInTheDocument();
    expect(screen.getByText(/Temsili veri/)).toBeInTheDocument();
  });

  it('en çok işlem görenler varsayılan hacme göre azalan; Hacim artan sıralama SAYISAL', async () => {
    desktopViewport();
    const user = userEvent.setup();
    renderRoute('/accounts');
    const grid = await screen.findByRole('grid', { name: 'En çok işlem gören şirketler' });

    expect(symbolsInOrder(grid)[0]).toBe('THYAO');

    // aria-sort "descending" → bir tıklama: sıralama kalkar, bir tıklama daha: artan
    const header = within(grid).getByRole('columnheader', { name: /Hacim/ });
    await user.click(header);
    await user.click(header);
    await waitFor(() => expect(header).toHaveAttribute('aria-sort', 'ascending'));
    // Alfabetik sıralama "14820000000" (THYAO) ile başlardı; sayısal en düşük hacim SISE (2,96 Mr)
    expect(symbolsInOrder(grid)[0]).toBe('SISE');
    expect(symbolsInOrder(grid).at(-1)).toBe('THYAO');
  });

  it('Değişim sütunu negatifleri doğru sıralar; Piyasa verileri sekmesi', async () => {
    desktopViewport();
    const user = userEvent.setup();
    renderRoute('/accounts');
    const grid = await screen.findByRole('grid', { name: 'En çok işlem gören şirketler' });

    await user.click(within(grid).getByRole('columnheader', { name: /Değişim/ }));
    const changes = within(grid)
      .getAllByRole('row')
      .slice(1)
      .map((r) => within(r).getAllByRole('gridcell')[3]?.textContent ?? '');
    const asNumber = changes.map((t) =>
      Number(t.replace('−', '-').replace('+', '').replace('%', '').replace(',', '.')),
    );
    expect(asNumber).toEqual([...asNumber].sort((a, b) => a - b));

    await user.click(screen.getByRole('tab', { name: 'Piyasa verileri' }));
    const instruments = await screen.findByRole('grid', { name: 'Piyasa verileri' });
    expect(within(instruments).getByText('BIST 100')).toBeInTheDocument();
    expect(within(instruments).getAllByText('Emtia').length).toBeGreaterThan(0);
  });

  it('dar ekranda şirket adı ve hacim gizlenir; sembol, fiyat, değişim görünür', async () => {
    renderRoute('/accounts'); // matchMedia yok → dar ekran
    const grid = await screen.findByRole('grid', { name: 'En çok işlem gören şirketler' });

    const headers = within(grid)
      .getAllByRole('columnheader')
      .map((h) => h.textContent);
    expect(headers).toEqual(['Sembol', 'Son (₺)', 'Değişim']);
  });

  it('piyasa verisi alınamazsa hesaplar etkilenmez, uyarı ve Tekrar dene', async () => {
    let fail = true;
    const base = createTestContainer();
    const real = base.resolve(Tokens.markets);
    const flaky: MarketService = {
      getOverview: (signal) =>
        fail
          ? Promise.reject(new ApiError(400, { title: 'Piyasa servisi kapalı' }))
          : real.getOverview(signal),
    };
    const user = userEvent.setup();
    renderRoute('/accounts', {
      container: base.createScope().registerValue(Tokens.markets, flaky),
    });

    expect(await screen.findByText(/Piyasa verileri alınamadı/)).toHaveTextContent(
      'Piyasa servisi kapalı',
    );
    expect(
      await screen.findByRole('button', { name: /Hesap seç: TRY hesabı/ }),
    ).toBeInTheDocument();

    fail = false;
    const alert = screen.getByText(/Piyasa verileri alınamadı/).closest('[role="alert"]');
    await user.click(within(alert as HTMLElement).getByRole('button', { name: 'Tekrar dene' }));
    expect(await screen.findByRole('region', { name: 'Döviz kurları' })).toBeInTheDocument();
  });
});
