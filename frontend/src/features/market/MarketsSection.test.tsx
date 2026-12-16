import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { buildFxBoard } from '../../mocks/market';
import { ApiError } from '../../services/http/errors';
import { Tokens } from '../../services/tokens';
import { override } from '../../test/override';
import { createTestContainer, renderRoute } from '../../test/renderRoute';

function withMarkets(overrides: Parameters<typeof override<object>>[1]) {
  const base = createTestContainer();
  return base
    .createScope()
    .registerValue(Tokens.markets, override(base.resolve(Tokens.markets), overrides));
}

describe('Hesaplarım · piyasalar (ui-refactors-2)', () => {
  it('üstteki toplam bakiye kartları yok; hesaplar açılır listede', async () => {
    renderRoute('/accounts');
    expect(await screen.findByRole('button', { name: /Hesap seç/ })).toBeInTheDocument();
    expect(screen.queryByText('Toplam varlıklar')).not.toBeInTheDocument();
    expect(
      screen.queryByRole('list', { name: 'Para birimi bazında toplam bakiye' }),
    ).not.toBeInTheDocument();
  });

  it('12 kur kartı slider içinde; ilk kart USD/TRY: son kur, değişim ve yön', async () => {
    renderRoute('/accounts');
    const carousel = await screen.findByRole('region', { name: 'Döviz kurları' });
    const slides = within(carousel)
      .getAllByRole('group', { hidden: true })
      .filter((g) => g.getAttribute('aria-roledescription') === 'slide');
    expect(slides).toHaveLength(12);
    const usdTry = within(carousel).getByRole('button', { name: /USD\/TRY/ });
    expect(usdTry).toHaveTextContent('51,2315');
    expect(usdTry).toHaveTextContent('+%0,05');
    expect(usdTry).toHaveTextContent('+0,0241, önceki güne göre yükseldi');
  });

  it('kart seçilince alttaki grafik o çifti gösterir', async () => {
    renderRoute('/accounts');
    const carousel = await screen.findByRole('region', { name: 'Döviz kurları' });
    expect(within(carousel).getByRole('button', { name: /USD\/TRY/ })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    expect(screen.getByRole('img', { name: /^USD\/TRY kuru/ })).toBeInTheDocument();

    // jsdom'da ekranda 1 kart: elle sonrakine geç, görünen kartı seç
    await userEvent.click(within(carousel).getByRole('button', { name: 'Sonraki kur' }));
    await userEvent.click(within(carousel).getByRole('button', { name: /EUR\/TRY/ }));

    expect(within(carousel).getByRole('button', { name: /EUR\/TRY/ })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    expect(screen.getByRole('img', { name: /^EUR\/TRY kuru/ })).toBeInTheDocument();
    // Grafiğin metin karşılığı: ekran okuyucu için günlük değer tablosu
    expect(screen.getByRole('table', { name: 'EUR/TRY günlük kurlar' })).toHaveTextContent(
      '55,0944',
    );
  });

  it('veri bayatsa uyarı gösterilir', async () => {
    renderRoute('/accounts', {
      container: withMarkets({
        getFx: () => Promise.resolve({ ...buildFxBoard(), stale: true }),
      }),
    });
    expect(await screen.findByText(/Veri güncel değil/)).toBeInTheDocument();
  });

  it('kurlar alınamazsa hisse tablosu yine görünür', async () => {
    renderRoute('/accounts', {
      container: withMarkets({
        getFx: () => Promise.reject(new ApiError(400, { title: 'Kur servisi kapalı' })),
      }),
    });
    expect(await screen.findByText(/Kurlar alınamadı/)).toHaveTextContent('Kur servisi kapalı');
    expect(await screen.findByRole('grid', { name: 'BIST 100 hisseleri' })).toBeInTheDocument();
  });
});

describe('BIST 100 tablosu', () => {
  async function grid() {
    renderRoute('/accounts');
    return screen.findByRole('grid', { name: 'BIST 100 hisseleri' });
  }

  const symbols = (g: HTMLElement) =>
    within(g)
      .getAllByRole('row')
      .slice(1)
      .map((r) => within(r).getAllByRole('gridcell')[0]?.textContent);

  it('endeks sırası, sayfa başına 25 satır, fiyat ve değişim', async () => {
    const g = await grid();
    expect(symbols(g)).toHaveLength(25);
    expect(symbols(g).slice(0, 4)).toEqual(['ASELS', 'BIMAS', 'TUPRS', 'THYAO']);
    const thyao = within(g).getByRole('row', { name: /THYAO/ });
    expect(thyao).toHaveTextContent('292,25');
    expect(thyao).toHaveTextContent('+%1,30');
    // jsdom'da medya sorgusu eşleşmez (dar ekran): şirket, fark, hacim ve grafik sütunları gizli
    expect(within(g).queryByRole('columnheader', { name: /Şirket/ })).not.toBeInTheDocument();
  });

  it('arama sembol ve şirket adında, Türkçe harf duyarsız', async () => {
    const g = await grid();
    await userEvent.type(screen.getByLabelText('Hisse ara'), 'türk hava');
    await waitFor(() => {
      expect(symbols(g)).toEqual(['THYAO']);
    });
    await userEvent.clear(screen.getByLabelText('Hisse ara'));
    await userEvent.type(screen.getByLabelText('Hisse ara'), 'İŞ');
    await waitFor(() => {
      expect(symbols(g)).toEqual(expect.arrayContaining(['ISCTR', 'ISMEN']));
    });
  });

  it('değişim sütunu sayısal sıralanır (metin değil): önce en çok artan', async () => {
    const g = await grid();
    await userEvent.click(within(g).getByRole('columnheader', { name: /Değişim/ }));
    const values = within(g)
      .getAllByRole('row')
      .slice(1, 6)
      .map((r) => r.textContent);
    const pcts = values.map((v) => {
      const m = /([+−]?)%(\d+),(\d+)/.exec(v);
      return m ? Number(`${m[1] === '−' ? '-' : ''}${m[2] ?? ''}.${m[3] ?? ''}`) : NaN;
    });
    expect(pcts.every(Number.isFinite)).toBe(true);
    // Number sadece test karşılaştırması için; azalan sıra
    expect(pcts).toEqual([...pcts].sort((a, b) => b - a));
  });
});
