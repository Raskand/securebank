import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { IBANS } from '../mocks/data';
import { db } from '../mocks/db';
import { server } from '../mocks/node';
import { maskIban } from '../shared/lib/format';
import { createHttpTestContainer, renderRoute } from '../test/renderRoute';

/** Gün 18: yönetici hesap arama, onay + gerekçeyle dondurma / açma (RTL + MSW, gerçek HTTP katmanı). */
function renderAdmin() {
  const user = userEvent.setup();
  const view = renderRoute('/admin', { container: createHttpTestContainer(), session: 'admin' });
  return { user, ...view };
}

const searchBox = () => screen.findByLabelText('IBAN veya kullanıcı adı');

describe('Yönetici ekranı (Gün 18)', () => {
  it('kullanıcı adıyla arar; tablo maskeli IBAN, kullanıcı ve durumu gösterir, bakiye yok', async () => {
    const { user } = renderAdmin();
    await user.type(await searchBox(), 'ara');

    const table = await screen.findByRole('table', { name: 'Arama sonuçları' });
    const rows = within(table).getAllByRole('row').slice(1);
    expect(rows).toHaveLength(3);
    expect(table).toHaveTextContent(maskIban(IBANS.TRY));
    expect(table).not.toHaveTextContent(IBANS.TRY);
    expect(table).toHaveTextContent('aras');
    expect(within(table).getByText('Bloke')).toBeInTheDocument(); // seed'deki EUR hesabı
    expect(table).not.toHaveTextContent('₺');
  });

  it('IBAN boşluklu yazılabilir; 3 karakterden kısa terimde istek atılmaz', async () => {
    const requests: string[] = [];
    server.events.on('request:start', ({ request }) => {
      if (request.url.includes('/admin/accounts')) requests.push(request.url);
    });
    const { user } = renderAdmin();
    const box = await searchBox();

    await user.type(box, 'TR');
    await new Promise((r) => setTimeout(r, 400));
    expect(requests).toHaveLength(0);

    await user.clear(box);
    await user.type(box, '0001 0012');
    const table = await screen.findByRole('table', { name: 'Arama sonuçları' });
    expect(within(table).getAllByRole('row')).toHaveLength(2); // başlık + USD hesabı
    server.events.removeAllListeners();
  });

  it('dondurma: onay penceresi, gerekçe zorunlu; onaylanınca tablo ve müşteri hesabı Bloke', async () => {
    const { user } = renderAdmin();
    await user.type(await searchBox(), IBANS.USD);
    await user.click(await screen.findByRole('button', { name: /^Dondur: TR56/ }));

    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText(/Gerekçe/), 'kısa');
    await user.click(within(dialog).getByRole('button', { name: 'Dondur' }));
    expect(await within(dialog).findByText('Gerekçe en az 5 karakter olmalı')).toBeInTheDocument();
    expect(db.accounts.find((a) => a.iban === IBANS.USD)?.status).toBe('ACTIVE');

    await user.type(within(dialog).getByLabelText(/Gerekçe/), ' tutar incelemesi');
    await user.click(within(dialog).getByRole('button', { name: 'Dondur' }));

    expect(await screen.findByText(/hesabı: Bloke/)).toHaveTextContent('TR56 ****');
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
    expect(db.accounts.find((a) => a.iban === IBANS.USD)?.status).toBe('FROZEN');
    expect(db.adminReasons.at(-1)).toEqual({
      iban: IBANS.USD,
      action: 'freeze',
      reason: 'kısa tutar incelemesi',
    });
    // Tablo tazelendi: artık "Dondurmayı kaldır"
    expect(
      await screen.findByRole('button', { name: /^Dondurmayı kaldır: TR56/ }),
    ).toBeInTheDocument();
  });

  it('dondurulan hesap müşteri tarafında Bloke ve transferde seçilemez', async () => {
    const account = db.accounts.find((a) => a.iban === IBANS.USD);
    if (account) account.status = 'FROZEN';
    const user = userEvent.setup();
    renderRoute('/transfer', { container: createHttpTestContainer() });

    await screen.findByRole('form', { name: 'Transfer formu' });
    await user.click(screen.getByRole('combobox', { name: /Gönderen hesap/ }));
    const option = await screen.findByRole('option', { name: /USD hesabı/ });
    expect(option).toHaveAttribute('aria-disabled', 'true');
  });

  it('dondurmayı kaldırma; sunucu hatası dialog içinde gösterilir, pencere açık kalır', async () => {
    const { user } = renderAdmin();
    await user.type(await searchBox(), IBANS.EUR);
    await user.click(await screen.findByRole('button', { name: /^Dondurmayı kaldır: TR12/ }));
    server.use(
      http.post(
        '*/api/admin/accounts/:iban/:action',
        () =>
          HttpResponse.json(
            { status: 500, code: 'INTERNAL_ERROR', detail: 'Beklenmeyen hata' },
            { status: 500, headers: { 'Content-Type': 'application/problem+json' } },
          ),
        { once: true },
      ),
    );

    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText(/Gerekçe/), 'Müşteri talebi doğrulandı');
    await user.click(within(dialog).getByRole('button', { name: 'Dondurmayı kaldır' }));

    expect(await within(dialog).findByRole('alert')).toBeInTheDocument();
    expect(db.accounts.find((a) => a.iban === IBANS.EUR)?.status).toBe('FROZEN');

    await user.click(within(dialog).getByRole('button', { name: 'Dondurmayı kaldır' }));
    expect(await screen.findByText(/hesabı: Aktif/)).toBeInTheDocument();
  });
});
