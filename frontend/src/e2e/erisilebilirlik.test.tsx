import { screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { IBANS } from '../mocks/data';
import { a11yViolations } from '../test/axe';
import { createHttpTestContainer, renderRoute } from '../test/renderRoute';

/**
 * Gün 14: ana ekranlarda axe-core ile erişilebilirlik denetimi (Lighthouse a11y puanının motoru). Hedef 0 ihlal; bir
 * PR yeni bir ihlal getirirse (etiketsiz alan, yanlış ARIA, boş düğme) CI kırılır.
 */
describe('Erişilebilirlik (axe-core)', () => {
  it.each([
    ['Giriş', '/login', () => screen.findByRole('button', { name: 'Giriş yap' })],
    ['Kayıt', '/register', () => screen.findByRole('button', { name: 'Kayıt ol' })],
    ['Hesaplarım', '/accounts', () => screen.findByRole('grid', { name: 'BIST 100 hisseleri' })],
    ['Transfer', '/transfer', () => screen.findByRole('form', { name: 'Transfer formu' })],
    // Gün 14 fix (denetim önerisi): DataGrid ve sekmeler
    // Gün 15 fix: sekmeler hesap yüklenmeden de çizilir; DataGrid'in VERİYLE gelmesini bekle
    [
      'Hesap detayı',
      `/accounts/${IBANS.TRY}`,
      async () => {
        const grid = await screen.findByRole('grid', { name: 'Hesap hareketleri' });
        await waitFor(() => {
          expect(within(grid).getAllByRole('row')[1]).toHaveTextContent(/₺/);
        });
        return grid;
      },
    ],
  ] as const)('%s ekranında ihlal yok', async (_name, path, ready) => {
    renderRoute(path, { container: createHttpTestContainer() });
    await ready();

    expect(await a11yViolations()).toEqual([]);
  });
});
