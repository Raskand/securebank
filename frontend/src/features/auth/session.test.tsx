import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it } from 'vitest';
import { IBANS } from '../../mocks/data';
import { mockAuth } from '../../mocks/handlers';
import { server } from '../../mocks/node';
import { mockSession } from '../../mocks/session';
import { isAppError } from '../../services/http/errors';
import { Tokens } from '../../services/tokens';
import { createHttpTestContainer, renderRoute } from '../../test/renderRoute';

/**
 * Gün 15: JWT oturum yönetimi, gerçek HTTP katmanı + MSW. `mockAuth.enforced`: token'sız ya da geçersiz token'lı istek
 * 401 alır (backend'deki JwtAuthenticationFilter gibi).
 */
const cleanups: (() => void)[] = [];
afterEach(() => {
  // Sadece kendi dinleyicilerimizi kaldır: removeAllListeners MSW'nin olay yayınını sonraki testlerde bozuyordu
  cleanups.splice(0).forEach((fn) => {
    fn();
  });
});

function countRefreshes() {
  const calls: { header: string | null }[] = [];
  const listener = ({ request }: { request: Request }) => {
    if (new URL(request.url).pathname.endsWith('/auth/refresh')) {
      calls.push({ header: request.headers.get('X-SecureBank-Refresh') });
    }
  };
  server.events.on('request:start', listener);
  cleanups.push(() => server.events.removeListener('request:start', listener));
  return calls;
}

async function login(user: ReturnType<typeof userEvent.setup>, name = 'aras') {
  await user.type(await screen.findByLabelText('Kullanıcı adı'), name);
  await user.type(screen.getByLabelText('Şifre'), 'Demo1234!');
  await user.click(screen.getByRole('button', { name: 'Giriş yap' }));
}

describe('Oturum (Gün 15)', () => {
  it('sayfa yenilenince (bellekte token yok) oturum refresh cookie ile geri gelir; CSRF başlığı gider', async () => {
    mockAuth.enforced = true;
    const refreshes = countRefreshes();

    renderRoute('/accounts', { container: createHttpTestContainer() });

    expect(await screen.findByRole('heading', { name: 'Hesaplarım' })).toBeInTheDocument();
    expect(await screen.findByRole('button', { name: /Hesap seç/ })).toBeInTheDocument(); // korumalı veri geldi
    expect(refreshes).toEqual([{ header: '1' }]);
  });

  it('oturum yoksa girişe; girişten sonra istenen sayfaya döner', async () => {
    mockAuth.enforced = true;
    const user = userEvent.setup();
    const { router } = renderRoute('/transfer?hesap=x', {
      container: createHttpTestContainer(),
      session: null,
    });

    expect(await screen.findByRole('heading', { name: 'Giriş yap' })).toBeInTheDocument();
    expect(screen.queryByText(/Oturumunuz sona erdi/)).not.toBeInTheDocument(); // hiç oturum yoktu
    await login(user);

    await waitFor(() => {
      expect(`${router.state.location.pathname}${router.state.location.search}`).toBe(
        '/transfer?hesap=x',
      );
    });
  });

  it('access token süresi dolunca aynı anda düşen istekler TEK refresh bekler, sonra hepsi tekrarlanır', async () => {
    mockAuth.enforced = true;
    const { router } = renderRoute('/accounts', { container: createHttpTestContainer() });
    await screen.findByRole('button', { name: /Hesap seç/ });
    const refreshes = countRefreshes();

    mockAuth.validTokens.clear(); // tüm access token'ların süresi doldu
    await router.navigate(`/accounts/${IBANS.TRY}`); // hesap, hareketler, limit... aynı anda istenir

    // Refresh tamamlanıp istekler yeni token'la tekrarlanınca gerçek veri gelir (iskelet satırlar değil)
    await waitFor(() => {
      expect(refreshes).toHaveLength(1);
    });
    expect(await screen.findByRole('tab', { name: 'Aylık özet' })).toBeInTheDocument();
    const grid = await screen.findByRole('grid');
    await waitFor(() => {
      expect(within(grid).getAllByRole('row')[1]).toHaveTextContent(/₺/);
    });
    expect(refreshes).toHaveLength(1); // ikinci bir refresh olmadı
  });

  it('refresh de başarısızsa "Oturumunuz sona erdi" ve giriş; girişten sonra aynı sayfa', async () => {
    mockAuth.enforced = true;
    const user = userEvent.setup();
    const { router } = renderRoute('/accounts', { container: createHttpTestContainer() });
    await screen.findByRole('button', { name: /Hesap seç/ });

    mockAuth.validTokens.clear();
    mockSession.set(null); // refresh cookie'si de geçersiz (ör. 7 gün doldu)
    await router.navigate(`/accounts/${IBANS.TRY}`);

    expect(await screen.findByText(/Oturumunuz sona erdi\. Devam etmek için/)).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/login');
    await login(user);
    await waitFor(() => {
      expect(router.state.location.pathname).toBe(`/accounts/${IBANS.TRY}`);
    });
  });

  it('çıkış: backend çağrılır, oturum kapanır, korumalı sayfa yeniden girişe yönlendirir', async () => {
    const user = userEvent.setup();
    const { router } = renderRoute('/accounts', { container: createHttpTestContainer() });
    await user.click(await screen.findByRole('button', { name: 'Kullanıcı menüsü' }));
    await user.click(await screen.findByRole('menuitem', { name: 'Çıkış yap' }));

    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/login');
    });
    expect(mockAuth.logoutCalls).toBe(1);
    expect(mockSession.get()).toBeNull();
    await router.navigate('/accounts');
    // ProtectedRoute geri yönlendirdi (gidilmek istenen adres state'te)
    await waitFor(() => {
      expect(router.state.location.state).toEqual({ from: '/accounts' });
    });
    expect(router.state.location.pathname).toBe('/login');
    expect(screen.getByRole('heading', { name: 'Giriş yap' })).toBeInTheDocument();
  });
});

describe('Roller (Gün 15)', () => {
  it('müşteri /admin → 403 sayfası; menüde Admin yok', async () => {
    const { router } = renderRoute('/admin');

    expect(await screen.findByText('Bu sayfaya erişim yetkin yok')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/forbidden');
  });

  it('UI gizlese de yetki backend’de: müşteri yönetici ucunu doğrudan çağırırsa 403', async () => {
    const { services } = renderRoute('/accounts', { container: createHttpTestContainer() });
    await screen.findByRole('button', { name: /Hesap seç/ });

    const error: unknown = await services
      .resolve(Tokens.admin)
      .freeze(IBANS.TRY)
      .catch((e: unknown) => e);

    expect(isAppError(error) && error.kind === 'api' && error.status).toBe(403);
  });

  it('yönetici: menüde Admin, hesabı dondurur', async () => {
    const user = userEvent.setup();
    renderRoute('/admin', { container: createHttpTestContainer(), session: 'admin' });

    const nav = await screen.findByRole('navigation', { name: 'Ana menü' });
    expect(nav).toHaveTextContent('Admin');
    await user.type(await screen.findByLabelText('IBAN'), IBANS.USD);
    await user.click(screen.getByRole('button', { name: 'Dondur' }));

    expect(await screen.findByText(/hesabı donduruldu/)).toHaveTextContent('TR56 ****');
  });
});
