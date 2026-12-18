import { describe, expect, it, vi } from 'vitest';
import { ApiError } from '../http/errors';
import type { HttpClient } from '../http/HttpClient';
import { HttpAuthService } from './AuthService';
import { InMemoryTokenStore } from './TokenStore';

describe('HttpAuthService.logout', () => {
  // Gün 15 fix: önceki davranış (hata olsa da token silinir, çıkılmış sayılır) değişti. HttpOnly refresh cookie'sini
  // JS silemez; sunucu iptal etmediyse "çıktın" demek yanlış güvence verirdi. Oturum açık kalır, kullanıcı tekrar dener.
  it('sunucu hata verirse hata fırlatılır ve oturum (token) açık kalır', async () => {
    const http: HttpClient = {
      request: () => Promise.reject(new ApiError(500, {})),
      download: () => Promise.reject(new Error('kullanılmıyor')),
    };
    const tokens = new InMemoryTokenStore();
    tokens.set('abc');

    await expect(new HttpAuthService(http, tokens).logout()).rejects.toBeInstanceOf(ApiError);
    expect(tokens.get()).toBe('abc');
  });
});

describe('HttpAuthService.refresh (Gün 15 fix)', () => {
  const client = (error: Error): HttpClient => ({
    request: () => Promise.reject(error),
    download: () => Promise.reject(new Error('kullanılmıyor')),
  });

  it('401: oturum bitti → expired, token silinir', async () => {
    const tokens = new InMemoryTokenStore();
    tokens.set('eski');
    await expect(
      new HttpAuthService(client(new ApiError(401, {})), tokens).refresh(),
    ).resolves.toBe('expired');
    expect(tokens.get()).toBeNull();
  });

  it('5xx ya da ağ hatası: oturum bitti DEĞİL → hata fırlatılır, token durur', async () => {
    const tokens = new InMemoryTokenStore();
    tokens.set('eski');
    await expect(
      new HttpAuthService(client(new ApiError(503, {})), tokens).refresh(),
    ).rejects.toBeInstanceOf(ApiError);
    await expect(
      new HttpAuthService(client(new TypeError('Failed to fetch')), tokens).refresh(),
    ).rejects.toBeInstanceOf(TypeError);
    expect(tokens.get()).toBe('eski');
  });
});

describe('HttpAuthService: sekmeler arası kullanıcı değişimi (Gün 15 fix-2)', () => {
  const user = (id: string) => ({ id, username: id, role: 'CUSTOMER' as const });

  /** login → refresh sırasıyla yanıt veren sahte istemci */
  const client = (...responses: unknown[]): HttpClient => ({
    request: () => Promise.resolve(responses.shift() as never),
    download: () => Promise.reject(new Error('kullanılmıyor')),
  });

  it('refresh BAŞKA kullanıcının token’ını getirirse kabul edilmez: false, token silinir', async () => {
    const aras = '0a6f1b2c-3d4e-4f50-8a1b-2c3d4e5f6a7b';
    const admin = '1b7f2c3d-4e5f-4a61-9b2c-3d4e5f6a7b8c';
    const tokens = new InMemoryTokenStore();
    const auth = new HttpAuthService(
      client(
        { accessToken: 'a', expiresIn: 900, user: user(aras) },
        { accessToken: 'b', expiresIn: 900, user: user(admin) }, // başka sekmede admin girdi
      ),
      tokens,
    );
    await auth.login({ username: 'aras', password: 'x' });

    await expect(auth.refresh()).resolves.toBe('superseded');
    expect(tokens.get()).toBeNull();
  });

  it('aynı kullanıcıysa token yenilenir', async () => {
    const aras = '0a6f1b2c-3d4e-4f50-8a1b-2c3d4e5f6a7b';
    const tokens = new InMemoryTokenStore();
    const auth = new HttpAuthService(
      client(
        { accessToken: 'a', expiresIn: 900, user: user(aras) },
        { accessToken: 'b', expiresIn: 900, user: user(aras) },
      ),
      tokens,
    );
    await auth.login({ username: 'aras', password: 'x' });

    await expect(auth.refresh()).resolves.toBe('refreshed');
    expect(tokens.get()).toBe('b');
  });
});

describe('HttpAuthService: yoldaki refresh ve oturum sürümü (Gün 15 fix-3)', () => {
  const aras = {
    id: '0a6f1b2c-3d4e-4f50-8a1b-2c3d4e5f6a7b',
    username: 'aras',
    role: 'CUSTOMER' as const,
  };
  const admin = {
    id: '1b7f2c3d-4e5f-4a61-9b2c-3d4e5f6a7b8c',
    username: 'admin',
    role: 'ADMIN' as const,
  };

  it.each([
    ['başka kullanıcının token’ı (başka sekmede çıkış + giriş)', admin],
    ['aynı kullanıcının token’ı (başka sekmede yalnızca çıkış)', aras],
  ])(
    'refresh yoldayken oturum unutulursa gelen token YAZILMAZ: %s',
    async (_case, responseUser) => {
      let answer: (value: unknown) => void = () => undefined;
      const calls: unknown[] = [{ accessToken: 'a', expiresIn: 900, user: aras }];
      const http: HttpClient = {
        request: () =>
          calls.length > 0
            ? Promise.resolve(calls.shift() as never)
            : new Promise((resolve) => {
                answer = resolve as (value: unknown) => void;
              }),
        download: () => Promise.reject(new Error('kullanılmıyor')),
      };
      const tokens = new InMemoryTokenStore();
      const auth = new HttpAuthService(http, tokens);
      await auth.login({ username: 'aras', password: 'x' });

      const pending = auth.refresh();
      await Promise.resolve();
      auth.forgetSession(); // duyuru: #userId artık null; eskiden kimlik kontrolü burada atlanıyordu
      answer({ accessToken: 'gec-gelen', expiresIn: 900, user: responseUser });

      await expect(pending).resolves.toBe('superseded');
      expect(tokens.get()).toBeNull();
    },
  );
});

describe('HttpAuthService: oturum sürümü refresh ÇAĞRILDIĞINDA okunur (Gün 16)', () => {
  it('Web Locks sırasında beklerken oturum unutulursa, kilit alındığında gelen token yazılmaz', async () => {
    const aras = {
      id: '0a6f1b2c-3d4e-4f50-8a1b-2c3d4e5f6a7b',
      username: 'aras',
      role: 'CUSTOMER' as const,
    };
    let releaseLock: () => void = () => undefined;
    const lockHeld = new Promise<void>((resolve) => {
      releaseLock = resolve;
    });
    const request = vi.fn((_m: string, path: string) =>
      Promise.resolve(
        (path.endsWith('login')
          ? { accessToken: 'a', expiresIn: 900, user: aras }
          : { accessToken: 'b', expiresIn: 900, user: aras }) as never,
      ),
    );
    vi.stubGlobal('navigator', {
      locks: {
        request: async (_name: string, task: () => Promise<unknown>) => {
          await lockHeld; // başka sekme kilidi tutuyor
          return task();
        },
      },
    });
    try {
      const tokens = new InMemoryTokenStore();
      const auth = new HttpAuthService(
        { request, download: () => Promise.reject(new Error('yok')) },
        tokens,
      );
      await auth.login({ username: 'aras', password: 'x' });

      const pending = auth.refresh(); // kilidi bekliyor
      auth.forgetSession(); // bu sırada başka sekmede çıkış duyuruldu
      releaseLock();

      await expect(pending).resolves.toBe('superseded');
      expect(tokens.get()).toBeNull();
    } finally {
      vi.unstubAllGlobals();
    }
  });
});
