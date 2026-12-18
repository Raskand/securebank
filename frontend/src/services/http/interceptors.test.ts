import { describe, expect, it, vi } from 'vitest';
import { z } from 'zod';
import { InMemoryTokenStore } from '../auth/TokenStore';
import { EventBus, type AppEventMap } from '../events/EventBus';
import { ApiError } from './errors';
import { FetchHttpClient } from './FetchHttpClient';
import {
  authHeaderInterceptor,
  availabilityInterceptor,
  forbiddenInterceptor,
  refreshOn401Interceptor,
} from './interceptors';

const Ok = z.object({ ok: z.boolean() });
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status });

/** Sahte backend: token "new" ise 200, değilse 401 döner. */
function setup(options: { refreshResult: boolean; status?: number }) {
  const tokens = new InMemoryTokenStore();
  tokens.set('old');
  const events = new EventBus<AppEventMap>();
  const refresh = vi.fn(async () => {
    await Promise.resolve();
    if (options.refreshResult) tokens.set('new');
    return options.refreshResult ? ('refreshed' as const) : ('expired' as const);
  });
  const fetchFn = vi.fn<typeof fetch>((_url, init) => {
    if (options.status) return Promise.resolve(json({ title: 'x' }, options.status));
    const auth = new Headers(init?.headers).get('Authorization');
    return Promise.resolve(auth === 'Bearer new' ? json({ ok: true }) : json({}, 401));
  });
  const http = new FetchHttpClient({
    baseUrl: '/api',
    fetchFn,
    interceptors: [
      authHeaderInterceptor(tokens),
      refreshOn401Interceptor({ refresh, events }),
      forbiddenInterceptor(events),
      availabilityInterceptor(events),
    ],
  });
  return { http, refresh, fetchFn, events };
}

describe('refreshOn401Interceptor', () => {
  it('401’de token yeniler ve isteği yeni token ile bir kez tekrarlar', async () => {
    const { http, refresh, fetchFn } = setup({ refreshResult: true });

    await expect(http.request('GET', '/accounts', { schema: Ok })).resolves.toEqual({ ok: true });
    expect(refresh).toHaveBeenCalledTimes(1);
    expect(fetchFn).toHaveBeenCalledTimes(2);
  });

  it('aynı anda 401 alan 3 istek için refresh TEK kez çağrılır (single-flight)', async () => {
    const { http, refresh } = setup({ refreshResult: true });

    await Promise.all([
      http.request('GET', '/a', { schema: Ok }),
      http.request('GET', '/b', { schema: Ok }),
      http.request('GET', '/c', { schema: Ok }),
    ]);
    expect(refresh).toHaveBeenCalledTimes(1);
  });

  it('refresh başarısızsa session:expired yayınlar ve 401’i iletir', async () => {
    const { http, events } = setup({ refreshResult: false });
    const expired = vi.fn();
    events.on('session:expired', expired);

    const error = await http.request('GET', '/accounts', { schema: Ok }).catch((e: unknown) => e);
    expect(error).toBeInstanceOf(ApiError);
    expect(error).toMatchObject({ status: 401 });
    expect(expired).toHaveBeenCalledWith({ reason: 'refresh-failed' });
  });

  it.each(['/auth/login', '/auth/refresh', '/auth/logout'])(
    '%s 401 alırsa refresh denemez (sonsuz döngü yok)',
    async (path) => {
      const { http, refresh } = setup({ refreshResult: true });
      await expect(http.request('POST', path, { schema: Ok })).rejects.toBeInstanceOf(ApiError);
      expect(refresh).not.toHaveBeenCalled();
    },
  );

  it('F5 sonrası /auth/me 401 → refresh → yeni token ile tekrar (login’e atılmaz)', async () => {
    const { http, refresh } = setup({ refreshResult: true });
    await expect(http.request('GET', '/auth/me', { schema: Ok })).resolves.toEqual({ ok: true });
    expect(refresh).toHaveBeenCalledTimes(1);
  });

  it('aynı anda 3 istek 401 alıp refresh de başarısız olursa session:expired TAM 1 kez yayınlanır', async () => {
    const { http, events, refresh } = setup({ refreshResult: false });
    const expired = vi.fn();
    events.on('session:expired', expired);

    await Promise.allSettled([
      http.request('GET', '/a', { schema: Ok }),
      http.request('GET', '/b', { schema: Ok }),
      http.request('GET', '/c', { schema: Ok }),
    ]);

    expect(refresh).toHaveBeenCalledTimes(1);
    expect(expired).toHaveBeenCalledTimes(1);
    expect(expired).toHaveBeenCalledWith({ reason: 'refresh-failed' });
  });

  it('oturum düştü → tekrar login → yine düştü: olay İKİNCİ kez de yayınlanır', async () => {
    const tokens = new InMemoryTokenStore();
    const events = new EventBus<AppEventMap>();
    const expired = vi.fn();
    events.on('session:expired', expired);
    const http = new FetchHttpClient({
      baseUrl: '/api',
      fetchFn: () => Promise.resolve(json({}, 401)),
      interceptors: [
        authHeaderInterceptor(tokens),
        // Sözleşme (HttpAuthService): refresh false dönerken token'ı da temizler
        refreshOn401Interceptor({
          refresh: () => {
            tokens.set(null);
            return Promise.resolve('expired' as const);
          },
          events,
          tokens,
        }),
      ],
    });

    await http.request('GET', '/accounts', { schema: Ok }).catch(() => undefined);
    expect(expired).toHaveBeenCalledTimes(1);

    tokens.set('yeni-oturum-tokeni'); // kullanıcı tekrar giriş yaptı
    await http.request('GET', '/accounts', { schema: Ok }).catch(() => undefined);
    expect(expired).toHaveBeenCalledTimes(2);
  });

  it('refresh başarılı ama tekrar yine 401 ise session:expired yayınlar', async () => {
    const tokens = new InMemoryTokenStore();
    const events = new EventBus<AppEventMap>();
    const expired = vi.fn();
    events.on('session:expired', expired);
    const http = new FetchHttpClient({
      baseUrl: '/api',
      fetchFn: () => Promise.resolve(json({}, 401)),
      interceptors: [
        authHeaderInterceptor(tokens),
        refreshOn401Interceptor({ refresh: () => Promise.resolve('refreshed' as const), events }),
      ],
    });

    await expect(http.request('GET', '/accounts', { schema: Ok })).rejects.toBeInstanceOf(ApiError);
    expect(expired).toHaveBeenCalledTimes(1);
    expect(expired).toHaveBeenCalledWith({ reason: 'retry-unauthorized' });
  });

  // Gün 15 fix-2 (denetim önerisi): refresh yapılamadıysa (ağ, 5xx) oturum bitti DEĞİL
  it('refresh hata fırlatırsa session:expired YAYINLANMAZ, asıl 401 çağırana gider', async () => {
    const tokens = new InMemoryTokenStore();
    const events = new EventBus<AppEventMap>();
    const expired = vi.fn();
    events.on('session:expired', expired);
    const refresh = vi.fn(() => Promise.reject(new ApiError(503, {})));
    const http = new FetchHttpClient({
      baseUrl: '/api',
      fetchFn: () => Promise.resolve(json({}, 401)),
      interceptors: [authHeaderInterceptor(tokens), refreshOn401Interceptor({ refresh, events })],
    });

    await expect(http.request('GET', '/accounts', { schema: Ok })).rejects.toMatchObject({
      status: 401,
    });
    expect(refresh).toHaveBeenCalledTimes(1);
    expect(expired).not.toHaveBeenCalled();
  });

  describe('Gün 16: oturum istek sırasında değişirse (Gün 15 fix-3 denetimi, Sorun 2)', () => {
    it('token’la giden istek 401 aldığında oturum unutulmuşsa refresh YAPILMAZ, tekrar edilmez, olay yok', async () => {
      const tokens = new InMemoryTokenStore();
      tokens.set('eski-oturum');
      const events = new EventBus<AppEventMap>();
      const expired = vi.fn();
      events.on('session:expired', expired);
      const refresh = vi.fn(() => Promise.resolve('refreshed' as const));
      const fetchFn = vi.fn<typeof fetch>(() => {
        tokens.set(null); // yanıt beklenirken başka sekmeden çıkış duyuruldu
        return Promise.resolve(json({}, 401));
      });
      const http = new FetchHttpClient({
        baseUrl: '/api',
        fetchFn,
        interceptors: [
          authHeaderInterceptor(tokens),
          refreshOn401Interceptor({ refresh, events, tokens }),
        ],
      });

      await expect(http.request('POST', '/transfers', { schema: Ok })).rejects.toMatchObject({
        status: 401,
      });
      expect(refresh).not.toHaveBeenCalled();
      expect(fetchFn).toHaveBeenCalledTimes(1); // eski istek yeni oturum adına tekrarlanmadı
      expect(expired).not.toHaveBeenCalled();
    });

    // Gün 17 (Gün 16 denetimi, Sorun 2): sahte refresh gerçek servis gibi davranıyor: yoldayken oturum unutulursa
    // 'superseded' döner (önceden testte true dönüyordu, gerçekte false dönüp "sona erdi" yayınlanıyordu)
    it('refresh beklenirken oturum unutulursa: tekrar yok, "oturum sona erdi" de YOK', async () => {
      const tokens = new InMemoryTokenStore();
      tokens.set('eski-oturum');
      const events = new EventBus<AppEventMap>();
      const expired = vi.fn();
      events.on('session:expired', expired);
      const refresh = vi.fn(() => {
        tokens.set(null); // forgetSession (başka sekmeden çıkış duyurusu)
        return Promise.resolve('superseded' as const);
      });
      const fetchFn = vi.fn<typeof fetch>(() => Promise.resolve(json({}, 401)));
      const http = new FetchHttpClient({
        baseUrl: '/api',
        fetchFn,
        interceptors: [
          authHeaderInterceptor(tokens),
          refreshOn401Interceptor({ refresh, events, tokens }),
        ],
      });

      await expect(http.request('GET', '/accounts', { schema: Ok })).rejects.toMatchObject({
        status: 401,
      });
      expect(fetchFn).toHaveBeenCalledTimes(1);
      expect(expired).not.toHaveBeenCalled();
    });

    it('refresh "superseded" ama bu arada aynı sekmede yeni giriş yapıldıysa yeni oturum girişe atılmaz', async () => {
      const tokens = new InMemoryTokenStore();
      tokens.set('eski-oturum');
      const events = new EventBus<AppEventMap>();
      const expired = vi.fn();
      events.on('session:expired', expired);
      const refresh = vi.fn(() => {
        tokens.set('yeni-giris'); // servis sürüm değişti diye 'superseded' döndü, token yeni girişin
        return Promise.resolve('superseded' as const);
      });
      const http = new FetchHttpClient({
        baseUrl: '/api',
        fetchFn: () => Promise.resolve(json({}, 401)),
        interceptors: [
          authHeaderInterceptor(tokens),
          refreshOn401Interceptor({ refresh, events, tokens }),
        ],
      });

      await http.request('GET', '/accounts', { schema: Ok }).catch(() => undefined);
      expect(expired).not.toHaveBeenCalled();
    });
  });
});

describe('forbidden ve availability', () => {
  it('403 api:forbidden yayınlar', async () => {
    const { http, events } = setup({ refreshResult: true, status: 403 });
    const forbidden = vi.fn();
    events.on('api:forbidden', forbidden);

    await http.request('GET', '/admin/users', { schema: Ok }).catch(() => undefined);
    expect(forbidden).toHaveBeenCalledWith(
      expect.objectContaining({ path: '/admin/users', message: expect.any(String) as string }),
    );
  });

  it('503 bandı açar; sonraki başarılı yanıt kapatır', async () => {
    const events = new EventBus<AppEventMap>();
    const availability = vi.fn();
    events.on('api:availability', availability);
    const responses = [json({}, 503), json({ ok: true })];
    const http = new FetchHttpClient({
      baseUrl: '/api',
      fetchFn: () => Promise.resolve(responses.shift() ?? json({ ok: true })),
      interceptors: [availabilityInterceptor(events)],
    });

    await http.request('GET', '/x', { schema: Ok }).catch(() => undefined);
    await http.request('GET', '/x', { schema: Ok });
    expect(availability.mock.calls).toEqual([[{ available: false }], [{ available: true }]]);
  });
});
