import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { delay, http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { server } from '../mocks/node';
import { createHttpTestContainer, renderRoute } from '../test/renderRoute';

/**
 * Gün 6: Hesaplarım'ın dört durumu. `server.use(...)` bir STUB'dır: sadece bu test için "bu uca şu yanıtı ver" der
 * (Mockito'daki `when(repo.findAll()).thenReturn(...)`'in karşılığı). afterEach'te `server.resetHandlers()` ile temizlenir.
 * Container HTTP modunda: gerçek FetchHttpClient → MSW. Yani zod şeması, ProblemDetail ayrıştırma da sınanır.
 */
const renderAccounts = () => renderRoute('/accounts', { container: createHttpTestContainer() });

const problem = (status: number, title: string) =>
  HttpResponse.json(
    { type: 'about:blank', title, status },
    { status, headers: { 'Content-Type': 'application/problem+json' } },
  );

describe('Hesaplarım durumları (server.use stub)', () => {
  it('yükleniyor: yanıt gelene kadar iskelet (aria-busy)', async () => {
    server.use(
      http.get('*/api/accounts', async () => {
        await delay('infinite');
        return HttpResponse.json([]);
      }),
    );
    const { container } = renderAccounts();

    await screen.findByRole('heading', { name: 'Hesaplarım' });
    await waitFor(() => {
      expect(container.querySelector('[aria-busy="true"]')).not.toBeNull();
    });
    expect(screen.queryByText('Henüz hesabın yok.')).not.toBeInTheDocument();
  });

  it('veri: varsayılan handler (seed) ile hesap kartı ve maskeli IBAN', async () => {
    renderAccounts();

    expect(
      await screen.findByRole('button', { name: /Hesap seç: TRY hesabı/ }),
    ).toBeInTheDocument();
    expect(screen.getAllByText('TR33 **** **** **** **** **** 1326').length).toBeGreaterThan(0);
    expect(screen.queryByText(/0006100519786457841326/)).not.toBeInTheDocument();
  });

  it('boş: hesap yoksa bilgi metni, toplamlar bölümü boş', async () => {
    server.use(
      http.get('*/api/accounts', () => HttpResponse.json([])),
      http.get('*/api/accounts/summary', () => HttpResponse.json([])),
    );
    renderAccounts();

    expect(await screen.findByText('Henüz hesabın yok.')).toBeInTheDocument();
    expect(
      screen.queryByRole('list', { name: 'Para birimi bazında toplam bakiye' }),
    ).not.toBeInTheDocument();
  });

  it('hata: ProblemDetail başlığı gösterilir, Tekrar dene ile düzelir', async () => {
    let healthy = false;
    server.use(
      http.get('*/api/accounts', () =>
        healthy ? undefined : problem(400, 'Hesaplar şu an listelenemiyor'),
      ),
    );
    renderAccounts();

    await waitFor(() => {
      expect(
        screen
          .getAllByRole('alert')
          .some((a) => a.textContent.includes('Hesaplar şu an listelenemiyor')),
      ).toBe(true);
    });

    healthy = true; // undefined dönen handler asıl (seed) handler'a düşer
    const retry = screen
      .getAllByRole('button', { name: 'Tekrar dene' })
      .find((b) => b.closest('[role="alert"]')?.textContent.includes('listelenemiyor'));
    if (!retry) throw new Error('Tekrar dene düğmesi bulunamadı');
    await userEvent.click(retry);

    expect(
      await screen.findByRole('button', { name: /Hesap seç: TRY hesabı/ }),
    ).toBeInTheDocument();
  });

  it('sözleşme ihlali: backend beklenmeyen gövde dönerse kullanıcıya teknik detay değil sade mesaj', async () => {
    server.use(http.get('*/api/accounts', () => HttpResponse.json([{ iban: 123 }])));
    renderAccounts();

    await waitFor(() => {
      expect(
        screen
          .getAllByRole('alert')
          .some((a) => a.textContent.includes('Beklenmeyen bir yanıt alındı')),
      ).toBe(true);
    });
  });
});
