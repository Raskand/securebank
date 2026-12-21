import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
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
      .freeze(IBANS.TRY, 'Doğrudan çağrı denemesi')
      .catch((e: unknown) => e);

    expect(isAppError(error) && error.kind === 'api' && error.status).toBe(403);
  });

  it('yönetici: menüde Admin, hesabı dondurur', async () => {
    const user = userEvent.setup();
    renderRoute('/admin', { container: createHttpTestContainer(), session: 'admin' });

    const nav = await screen.findByRole('navigation', { name: 'Ana menü' });
    expect(nav).toHaveTextContent('Admin');
    await user.type(await screen.findByLabelText('IBAN veya kullanıcı adı'), IBANS.USD);
    await user.click(await screen.findByRole('button', { name: /^Dondur: TR56/ }));
    const dialog = await screen.findByRole('dialog');
    await user.type(within(dialog).getByLabelText(/Gerekçe/), 'Şüpheli işlem incelemesi');
    await user.click(within(dialog).getByRole('button', { name: 'Dondur' }));

    expect(await screen.findByText(/hesabı: Bloke/)).toHaveTextContent('TR56 ****');
  });
});

describe('Gün 15 fix: refresh yarışı ve kesintiler', () => {
  it('StrictMode (dev) açılışta effect iki kez çalışsa da TEK refresh gider, oturum düşmez', async () => {
    mockAuth.enforced = true;
    const refreshes = countRefreshes();

    renderRoute('/accounts', { container: createHttpTestContainer(), strict: true });

    expect(await screen.findByRole('button', { name: /Hesap seç/ })).toBeInTheDocument();
    expect(refreshes).toHaveLength(1);
    expect(mockSession.get()).not.toBeNull(); // rotasyonda kaybeden istek cookie'yi silmedi
  });

  it('aynı anda iki refresh çağrısı (açılış + 401) tek isteği paylaşır', async () => {
    mockSession.set({
      id: '0a6f1b2c-3d4e-4f50-8a1b-2c3d4e5f6a7b',
      username: 'aras',
      role: 'CUSTOMER',
    });
    const container = createHttpTestContainer();
    const refreshes = countRefreshes();
    const auth = container.resolve(Tokens.auth);

    const results = await Promise.all([auth.refresh(), auth.refresh()]);

    expect(results).toEqual(['refreshed', 'refreshed']);
    expect(refreshes).toHaveLength(1);
  });

  it('açılışta sunucuya ulaşılamazsa girişe atmaz: "Tekrar dene" ile oturum geri gelir', async () => {
    let calls = 0;
    server.use(
      http.post('*/api/auth/refresh', () => {
        calls += 1;
        return calls === 1
          ? HttpResponse.json(
              { status: 503, title: 'Hizmet kullanılamıyor' },
              { status: 503, headers: { 'Content-Type': 'application/problem+json' } },
            )
          : undefined; // asıl handler
      }),
    );
    const user = userEvent.setup();
    const { router } = renderRoute('/accounts', { container: createHttpTestContainer() });

    expect(await screen.findByText('Sunucuya ulaşılamıyor')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/accounts');
    await user.click(screen.getByRole('button', { name: 'Tekrar dene' }));

    expect(await screen.findByRole('button', { name: /Hesap seç/ })).toBeInTheDocument();
  });

  it('401 sonrası refresh 5xx dönerse oturum kapatılmaz, girişe atılmaz', async () => {
    mockAuth.enforced = true;
    const { router } = renderRoute('/accounts', { container: createHttpTestContainer() });
    await screen.findByRole('button', { name: /Hesap seç/ });
    server.use(
      http.post('*/api/auth/refresh', () =>
        HttpResponse.json(
          { status: 503, title: 'Hizmet kullanılamıyor' },
          { status: 503, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );

    const refreshes = countRefreshes();
    mockAuth.validTokens.clear();
    await router.navigate(`/accounts/${IBANS.TRY}`);

    // Gün 15 fix-2 (denetim): önce refresh'in GERÇEKTEN gittiğini bekle; yoksa test hiçbir şey olmadan da geçerdi
    await waitFor(() => {
      expect(refreshes).toHaveLength(1);
    });
    // Hata ekranı/uyarısı olabilir ama oturum bitti denmez
    await waitFor(() => {
      expect(screen.queryByRole('progressbar')).not.toBeInTheDocument();
    });
    expect(router.state.location.pathname).toBe(`/accounts/${IBANS.TRY}`);
    expect(screen.queryByText(/Oturumunuz sona erdi/)).not.toBeInTheDocument();
  });

  it('çıkış başarısızsa kullanıcıya söylenir, oturum açık kalır', async () => {
    server.use(
      http.post('*/api/auth/logout', () =>
        HttpResponse.json(
          { status: 503, title: 'Hizmet kullanılamıyor', code: 'AUTH_UNAVAILABLE' },
          { status: 503, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );
    const user = userEvent.setup();
    const { router } = renderRoute('/accounts', { container: createHttpTestContainer() });
    await user.click(await screen.findByRole('button', { name: 'Kullanıcı menüsü' }));
    await user.click(await screen.findByRole('menuitem', { name: 'Çıkış yap' }));

    expect(await screen.findByText(/Çıkış tamamlanamadı/)).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/accounts');
  });
});

describe('Gün 15 fix-2: sekmeler arası oturum', () => {
  function otherTab(message: unknown) {
    const channel = new BroadcastChannel('securebank-auth');
    channel.postMessage(message);
    channel.close();
  }

  it('başka sekmede çıkış yapılınca bu sekme de girişe döner', async () => {
    const { router } = renderRoute('/accounts', { container: createHttpTestContainer() });
    await screen.findByRole('button', { name: /Hesap seç/ });

    otherTab({ type: 'logout' });

    expect(await screen.findByText(/Başka bir sekmede çıkış yapıldı/)).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/login');
  });

  it('başka sekmede BAŞKA kullanıcı girerse bu sekme girişe döner; aynı kullanıcıysa devam', async () => {
    const { router } = renderRoute('/accounts', { container: createHttpTestContainer() });
    await screen.findByRole('button', { name: /Hesap seç/ });
    const me = mockSession.get();
    if (!me) throw new Error('oturum yok');

    otherTab({ type: 'login', userId: me.id });
    await new Promise((resolve) => setTimeout(resolve, 50));
    expect(router.state.location.pathname).toBe('/accounts');

    otherTab({ type: 'login', userId: '1b7f2c3d-4e5f-4a61-9b2c-3d4e5f6a7b8c' });
    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/login');
    });
  });
});

describe('Gün 15 fix-3: duyuruyu gönderen taraf ve /me 401', () => {
  function listen() {
    const received: unknown[] = [];
    const channel = new BroadcastChannel('securebank-auth');
    channel.onmessage = (event: MessageEvent) => {
      received.push(event.data);
    };
    return { received, close: () => channel.close() };
  }

  it('girişte kullanıcı kimliğiyle, çıkışta "logout" duyurulur', async () => {
    const other = listen();
    try {
      const user = userEvent.setup();
      renderRoute('/login', { container: createHttpTestContainer(), session: null });
      await user.type(await screen.findByLabelText('Kullanıcı adı'), 'aras');
      await user.type(screen.getByLabelText('Şifre'), 'Demo1234!');
      await user.click(screen.getByRole('button', { name: 'Giriş yap' }));
      await waitFor(() => {
        expect(other.received).toContainEqual({
          type: 'login',
          userId: expect.any(String) as string,
        });
      });

      await user.click(await screen.findByRole('button', { name: 'Kullanıcı menüsü' }));
      await user.click(await screen.findByRole('menuitem', { name: /Çıkış yap/ }));
      await waitFor(() => {
        expect(other.received).toContainEqual({ type: 'logout' });
      });
    } finally {
      other.close();
    }
  });

  it('açılışta refresh başarılı ama /auth/me 401 → giriş ekranı "Oturumunuz sona erdi" der', async () => {
    server.use(
      http.get('*/api/auth/me', () =>
        HttpResponse.json(
          { status: 401, title: 'Kimlik doğrulama gerekli', code: 'UNAUTHORIZED' },
          { status: 401, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    );
    const { router } = renderRoute('/accounts', { container: createHttpTestContainer() });

    expect(await screen.findByText(/Oturumunuz sona erdi/)).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/login');
    expect(screen.queryByText('Sunucuya ulaşılamıyor')).not.toBeInTheDocument();
  });
});
