import { act, fireEvent, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import type { AccountService } from './services/accounts/AccountService';
import { ApiError } from './services/http/errors';
import { Tokens } from './services/tokens';
import { createTestContainer, renderRoute } from './test/renderRoute';

/**
 * MoneyText'in ekran okuyucuya okunan metni: görünmez yön adı + işaret + tutar ("Gelen +₺85.000,00").
 * aria-label yerine sr-only metin kullanıldığı için (rolsüz span'de aria-label okunmaz) metin içeriğine bakılır.
 */
const spokenMoney = (text: string) => (_: string, el: Element | null) =>
  el?.textContent === text && el.querySelector(':scope > .sr-only') !== null;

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
    renderRoute('/accounts/TR330006100519786457841326?from=2026-11-01&to=2026-12-31');

    expect(await screen.findByText('TR33 **** **** **** **** **** 1326')).toBeInTheDocument();
    await screen.findByRole('grid', { name: 'Hesap hareketleri' });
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
      getStatement: () => Promise.reject(new Error('kullanılmıyor')),
      open: () => Promise.reject(new Error('kullanılmıyor')),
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
    const original = Object.getOwnPropertyDescriptor(navigator, 'clipboard');
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
    try {
      renderRoute('/accounts');

      await userEvent.click(await screen.findByRole('button', { name: /IBAN'ı kopyala/ }));

      expect(writeText).toHaveBeenCalledWith('TR330006100519786457841326');
      expect(await screen.findByText('IBAN kopyalandı')).toBeInTheDocument();
      expect(screen.queryByText(/0006100519786457841326/)).not.toBeInTheDocument();
    } finally {
      // Sahte pano sonraki testlere sızmasın (Gün 3 denetimi)
      if (original) Object.defineProperty(navigator, 'clipboard', original);
      else Reflect.deleteProperty(navigator, 'clipboard');
    }
  });

  it('toplamlar alınamazsa sessiz kalmaz: uyarı ve Tekrar dene', async () => {
    const base = createTestContainer();
    const real = base.resolve(Tokens.accounts);
    let fail = true;
    // Gerçek (in-memory) servis; sadece summary ilk çağrıda 400 döner (4xx: otomatik retry yok, test hızlı)
    // Not: `...real` KULLANILMAZ: sınıf örneğinde metotlar prototype'tadır, spread onları kopyalamaz.
    const flaky: AccountService = {
      list: (signal) => real.list(signal),
      getByIban: (iban, signal) => real.getByIban(iban, signal),
      listTransactions: (iban, signal) => real.listTransactions(iban, signal),
      getStatement: (iban, range, signal) => real.getStatement(iban, range, signal),
      open: (request) => real.open(request),
      summary: (signal) =>
        fail
          ? Promise.reject(new ApiError(400, { title: 'Özet servisi geçici olarak kapalı' }))
          : real.summary(signal),
    };
    renderRoute('/accounts', {
      container: base.createScope().registerValue(Tokens.accounts, flaky),
    });

    expect(await screen.findByText(/Toplam bakiyeler alınamadı/)).toHaveTextContent(
      'Özet servisi geçici olarak kapalı',
    );
    // Hesap listesi etkilenmez
    expect(screen.getByRole('button', { name: /Hesap seç: TRY hesabı/ })).toBeInTheDocument();

    fail = false;
    await userEvent.click(screen.getByRole('button', { name: 'Tekrar dene' }));
    expect(
      await screen.findByRole('list', { name: 'Para birimi bazında toplam bakiye' }),
    ).toHaveTextContent('₺125.430,75');
  });
});

describe('hesap detayı ve ekstre (Gün 4)', () => {
  const TRY_DETAIL = '/accounts/TR330006100519786457841326';

  it('tarih aralığındaki gelen/giden toplamlarını ve işlemleri gösterir', async () => {
    renderRoute(`${TRY_DETAIL}?from=2026-11-01&to=2026-12-31`);

    // Toplamları backend (burada MSW) hesaplar; önyüz sadece formatlar
    expect(await screen.findByTestId('total-incoming')).toHaveTextContent('₺171.950,00');
    expect(screen.getByTestId('total-outgoing')).toHaveTextContent('₺21.889,75');
    // Liste bekleyen/başarısız işlemleri de gösterir, toplamlar göstermez: kartta açıkça yazar
    expect(screen.getAllByText('Sadece tamamlanan işlemler')).toHaveLength(2);

    const grid = screen.getByRole('grid', { name: 'Hesap hareketleri' });
    expect(within(grid).getByText('Kira payı')).toBeInTheDocument();
    // Gelen işlem işaretli ve maskeli karşı taraf
    expect(within(grid).getAllByText(spokenMoney('Gelen +₺85.000,00'))).toHaveLength(2);
    expect(within(grid).getAllByText('TR98 **** **** **** **** **** 7890').length).toBeGreaterThan(
      0,
    );

    const top = screen.getByRole('region', { name: 'En yüksek 5 işlem' });
    expect(within(top).getAllByRole('listitem')).toHaveLength(5);
  });

  it('dar tarih aralığında sadece o günlerin işlemleri listelenir', async () => {
    renderRoute(`${TRY_DETAIL}?from=2026-12-01&to=2026-12-31`);

    expect(await screen.findByTestId('total-incoming')).toHaveTextContent('₺86.200,00');
    const grid = screen.getByRole('grid', { name: 'Hesap hareketleri' });
    expect(within(grid).queryByText('Kira payı')).not.toBeInTheDocument();
    expect(within(grid).getByText('Hediye')).toBeInTheDocument();
  });

  it('başlangıç bitişten sonraysa hata gösterilir ve sorgu atılmaz', async () => {
    renderRoute(`${TRY_DETAIL}?from=2026-12-10&to=2026-12-01`);

    expect(await screen.findByText('Başlangıç tarihi bitişten sonra olamaz')).toBeInTheDocument();
    expect(screen.queryByTestId('total-incoming')).not.toBeInTheDocument();
  });

  it("tarih değişince filtre URL'e yazılır", async () => {
    const { router } = renderRoute(`${TRY_DETAIL}?from=2026-11-01&to=2026-12-31`);
    const start = await screen.findByLabelText('Başlangıç');

    act(() => {
      // type="date" input'u userEvent ile yazmak jsdom'da güvenilir değil; change olayı yeterli
      fireEvent.change(start, { target: { value: '2026-12-01' } });
    });

    expect(router.state.location.search).toContain('from=2026-12-01');
    expect(await screen.findByTestId('total-incoming')).toHaveTextContent('₺86.200,00');
  });

  it('geçerli aralıktan GEÇERSİZ aralığa geçilince önceki aralığın rakamları ekranda kalmaz', async () => {
    renderRoute(`${TRY_DETAIL}?from=2026-11-01&to=2026-12-31`);
    expect(await screen.findByTestId('total-incoming')).toHaveTextContent('₺171.950,00');

    act(() => {
      fireEvent.change(screen.getByLabelText('Başlangıç'), { target: { value: '2027-01-15' } });
    });

    expect(await screen.findByText('Başlangıç tarihi bitişten sonra olamaz')).toBeInTheDocument();
    expect(screen.queryByTestId('total-incoming')).not.toBeInTheDocument();
    // Grid hiç çizilmez: kırmızı hatanın altında ne eski satırlar ne de "Satır yok" görünür
    expect(screen.queryByRole('grid', { name: 'Hesap hareketleri' })).not.toBeInTheDocument();
    expect(screen.queryByText('Kira payı')).not.toBeInTheDocument();
  });

  it('takvimde olmayan tarih (31 Şubat) reddedilir', async () => {
    renderRoute(`${TRY_DETAIL}?from=2026-02-31&to=2026-03-05`);

    expect(await screen.findByText('Geçerli bir tarih gir (YYYY-MM-DD)')).toBeInTheDocument();
    expect(screen.queryByTestId('total-incoming')).not.toBeInTheDocument();
  });

  it('olmayan hesap için uygulama içi 404 gösterilir', async () => {
    renderRoute('/accounts/TR000000000000000000000000');

    expect(await screen.findByRole('heading', { name: 'Hesap bulunamadı' })).toBeInTheDocument();
    expect(screen.getByRole('navigation', { name: 'Ana menü' })).toBeInTheDocument();
  });

  it('geçersiz IBAN parametresinde istek atmadan 404 gösterilir', async () => {
    renderRoute('/accounts/abc');

    expect(await screen.findByRole('heading', { name: 'Hesap bulunamadı' })).toBeInTheDocument();
  });
});
