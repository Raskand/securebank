import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { IBANS } from '../mocks/data';
import { mockAuth } from '../mocks/handlers';
import { createHttpTestContainer, renderRoute } from '../test/renderRoute';

/**
 * Gün 14: uçtan uca senaryo, tek akışta: kayıt → giriş → hesap aç → transfer → hesap hareketleri (ekstre).
 *
 * Gerçek HTTP katmanı + MSW (backend ile aynı sözleşme ve kurallar): ekranlar arası geçişler, form doğrulamaları,
 * idempotency anahtarı ve önbellek tazeleme birlikte çalışıyor mu? Tek tek ekran testleri bunu göstermez: transfer
 * sonrası hesap hareketlerinin TAZELENMESİ ancak akış uçtan uca koşulunca sınanır.
 *
 * Not: MSW'de hesaplar tek bir sahte veritabanında (demo kullanıcının hesapları); gerçek backend'de yeni kullanıcı
 * boş başlar. Aynı senaryonun gerçek backend'le elle denenmesi: README "Uçtan uca manuel senaryo".
 */
describe('Uçtan uca: kayıt → giriş → hesap aç → transfer → ekstre (Gün 14)', () => {
  it('tüm akış', async () => {
    // Gün 14 fix: token'sız istek 401 alsın; sonraki adımlar girişin gerçekten işe yaradığını da sınar
    mockAuth.enforced = true;
    const user = userEvent.setup();
    const { router } = renderRoute('/register', { container: createHttpTestContainer() });

    // 1. Kayıt
    await user.type(await screen.findByLabelText('Kullanıcı adı'), 'uctan.uca');
    await user.type(screen.getByLabelText('Şifre'), 'Guclu.Sifre.2026');
    await user.type(screen.getByLabelText('Şifre (tekrar)'), 'Guclu.Sifre.2026');
    await user.click(screen.getByRole('button', { name: 'Kayıt ol' }));
    expect(await screen.findByText(/Kaydın tamamlandı/)).toBeInTheDocument();

    // 2. Giriş (kullanıcı adı kayıttan dolu gelir)
    await user.type(screen.getByLabelText('Şifre'), 'Guclu.Sifre.2026');
    await user.click(screen.getByRole('button', { name: 'Giriş yap' }));
    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/accounts');
    });

    // 3. Hesap aç (EUR)
    await user.click(await screen.findByRole('button', { name: 'Hesap aç' }));
    const dialog = await screen.findByRole('dialog', { name: 'Yeni hesap aç' });
    await user.click(within(dialog).getByRole('radio', { name: /Euro/ }));
    await user.click(within(dialog).getByRole('button', { name: 'Hesap aç' }));
    expect(await screen.findByText(/EUR hesabın açıldı/)).toBeInTheDocument();

    // 4. Gün 14 fix: transferden ÖNCE hesap hareketlerini aç → önbellekte ESKİ liste olsun. Yoksa (ilk açılış)
    // useCreateTransfer'daki invalidateQueries silinse de test geçerdi.
    await router.navigate(`/accounts/${IBANS.TRY}`);
    const before = await screen.findByRole('grid');
    await waitFor(() => {
      expect(within(before).getAllByRole('row').length).toBeGreaterThan(1);
    });
    expect(within(before).getAllByRole('row')[1]).not.toHaveTextContent(/125,50/);

    // 5. Transfer: TRY hesabından Elif'e 125,50 TL
    await router.navigate(`/transfer?hesap=${IBANS.TRY}`);
    await screen.findByRole('form', { name: 'Transfer formu' });
    await user.type(screen.getByLabelText('Alıcı IBAN'), IBANS.ELIF);
    await user.type(screen.getByLabelText('Tutar'), '125,5');
    await user.click(screen.getByRole('button', { name: 'Devam et' }));
    const confirm = await screen.findByRole('dialog', { name: 'Transferi onayla' });
    expect(confirm).toHaveTextContent('₺125,50');
    await user.click(within(confirm).getByRole('button', { name: 'Onayla' }));
    expect(await screen.findByRole('heading', { name: 'Dekont' })).toBeInTheDocument();

    // 6. Ekstre: gönderen hesabın hareketlerinde yeni transfer en üstte (önbellek tazelenmiş)
    await router.navigate(`/accounts/${IBANS.TRY}`);
    const grid = await screen.findByRole('grid');
    await waitFor(() => {
      const firstRow = within(grid).getAllByRole('row')[1];
      expect(firstRow).toHaveTextContent(/125,50/);
    });
  }, 30_000); // Beş ekran + iki lazy chunk (DataGrid): CI'da varsayılan 5 sn yetmiyor
});
