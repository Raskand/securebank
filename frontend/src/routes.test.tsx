import { act, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import type { AccountService } from './services/accounts/AccountService';
import { ApiError } from './services/http/errors';
import { Tokens } from './services/tokens';
import { createTestContainer, renderRoute } from './test/renderRoute';

describe('route iskeleti', () => {
  it('/ adresi Hesaplarım ekranına yönlendirir ve sol menüyü gösterir', async () => {
    const { router } = renderRoute('/');

    expect(await screen.findByRole('heading', { name: 'Hesaplarım' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/accounts');

    const nav = screen.getByRole('navigation', { name: 'Ana menü' });
    expect(nav).toHaveTextContent('Para Transferi');
    expect(nav).toHaveTextContent('Admin');
  });

  it('menüden Para Transferi ekranına geçilir', async () => {
    const { router } = renderRoute('/accounts');

    await userEvent.click(screen.getByRole('link', { name: 'Para Transferi' }));

    expect(await screen.findByRole('heading', { name: 'Para Transferi' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/transfer');
  });

  it('hesap detayında IBAN maskelenmiş görünür', async () => {
    renderRoute('/accounts/TR330006100519786457841326');

    expect(await screen.findByText('IBAN: TR33 **** **** **** **** **** 1326')).toBeInTheDocument();
    expect(screen.queryByText(/0006100519786457841326/)).not.toBeInTheDocument();
  });

  it('login ekranı menüsüz açılır', async () => {
    renderRoute('/login');

    expect(await screen.findByRole('heading', { name: 'Giriş yap' })).toBeInTheDocument();
    expect(screen.queryByRole('navigation', { name: 'Ana menü' })).not.toBeInTheDocument();
  });

  it('bilinmeyen adres 404 ekranını gösterir', async () => {
    renderRoute('/olmayan-sayfa');

    expect(await screen.findByRole('heading', { name: 'Sayfa bulunamadı' })).toBeInTheDocument();
  });

  it('Hesaplarım varsayılan olarak TRY hesabını gösterir', async () => {
    renderRoute('/accounts');

    const card = await screen.findByRole('region', { name: 'Seçili hesap' });
    expect(await within(card).findByText('₺125.430,75')).toBeInTheDocument();
    expect(within(card).getAllByText('TR33 **** **** **** **** **** 1326').length).toBeGreaterThan(
      0,
    );
    expect(within(card).queryByText('$3.200,00')).not.toBeInTheDocument();
  });

  it('hesap seçiciden USD seçilince kartta USD hesabı kalır', async () => {
    const { router } = renderRoute('/accounts');
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: /Hesap seç: TRY hesabı/ }));
    const menu = await screen.findByRole('menu', { name: 'Hesaplarım' });
    expect(menu).toHaveTextContent('USD hesabı');
    expect(menu).toHaveTextContent('EUR hesabı');
    expect(menu).toHaveTextContent('Bloke');

    await user.click(screen.getByRole('menuitem', { name: /USD hesabı/ }));

    const card = screen.getByRole('region', { name: 'Seçili hesap' });
    expect(await within(card).findByText('$3.200,00')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Hesap seç: USD hesabı/ })).toBeInTheDocument();
    expect(router.state.location.search).toMatch(/^\?hesap=/);
  });

  it('servis hata verirse kullanıcıya ProblemDetail mesajı gösterilir', async () => {
    const failing: AccountService = {
      list: () =>
        Promise.reject(new ApiError(503, { title: 'Hesap servisi geçici olarak kapalı' })),
      getByIban: () => Promise.reject(new Error('kullanılmıyor')),
      listTransactions: () => Promise.reject(new Error('kullanılmıyor')),
      summary: () => Promise.resolve([]),
    };
    const container = createTestContainer().createScope().registerValue(Tokens.accounts, failing);

    renderRoute('/accounts', { container });

    expect(await screen.findByRole('alert', {}, { timeout: 3000 })).toHaveTextContent(
      'Hesap servisi geçici olarak kapalı',
    );
  });

  it('403 olayı ekranda uyarı bildirimi gösterir', async () => {
    const { services } = renderRoute('/accounts');
    await screen.findByRole('heading', { name: 'Hesaplarım' });

    act(() => {
      services.resolve(Tokens.events).emit('api:forbidden', {
        message: 'Bu işlem için yetkin yok.',
        path: '/admin',
      });
    });

    expect(await screen.findByText('Bu işlem için yetkin yok.')).toBeInTheDocument();
  });

  it('oturum düşerse login’e yönlendirir ve bilgi verir', async () => {
    const { services, router } = renderRoute('/accounts');
    await screen.findByRole('heading', { name: 'Hesaplarım' });

    act(() => {
      services.resolve(Tokens.events).emit('session:expired', { reason: 'refresh-failed' });
    });

    expect(await screen.findByRole('heading', { name: 'Giriş yap' })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/login');
    expect(await screen.findByText('Oturumun sona erdi, tekrar giriş yap.')).toBeInTheDocument();
  });

  it('503 olayı servis bandını açar, düzelince kapatır', async () => {
    const { services } = renderRoute('/accounts');
    await screen.findByRole('heading', { name: 'Hesaplarım' });
    const events = services.resolve(Tokens.events);

    act(() => {
      events.emit('api:availability', { available: false });
    });
    expect(screen.getByText(/servisleri şu an yanıt vermiyor/)).toBeInTheDocument();

    act(() => {
      events.emit('api:availability', { available: true });
    });
    expect(screen.queryByText(/servisleri şu an yanıt vermiyor/)).not.toBeInTheDocument();
  });

  it('para birimi bazında toplamları gösterir (toplamı servis hesaplar)', async () => {
    renderRoute('/accounts');
    const list = await screen.findByRole('list', { name: 'Para birimi bazında toplam bakiye' });
    expect(list).toHaveTextContent('Türk Lirası · 1 hesap');
    expect(list).toHaveTextContent('₺125.430,75');
    expect(list).toHaveTextContent('$3.200,00');
  });

  it('IBAN kopyalama tam IBAN’ı panoya yazar, ekranda maskeli kalır', async () => {
    const writeText = vi.fn(() => Promise.resolve());
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
    renderRoute('/accounts');

    await userEvent.click(await screen.findByRole('button', { name: "IBAN'ı kopyala" }));

    expect(writeText).toHaveBeenCalledWith('TR330006100519786457841326');
    expect(await screen.findByText('IBAN kopyalandı')).toBeInTheDocument();
    expect(screen.queryByText(/0006100519786457841326/)).not.toBeInTheDocument();
  });
});
