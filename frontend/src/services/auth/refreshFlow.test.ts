import { afterEach, describe, expect, it } from 'vitest';
import { mockAuth } from '../../mocks/handlers';
import { server } from '../../mocks/node';
import { createHttpTestContainer } from '../../test/renderRoute';
import { Tokens } from '../tokens';

/**
 * 401 → refresh → isteği tekrarla akışı, gerçek FetchHttpClient + interceptor'lar ve MSW ile UÇTAN UCA
 * (Gün 2 ve 3 denetimlerinin önerisi). MSW artık sadece login/refresh'in verdiği token'ları kabul ediyor.
 */
const seen: string[] = [];
const onRequest = ({ request }: { request: Request }) => {
  seen.push(`${request.method} ${new URL(request.url).pathname}`);
};
server.events.on('request:start', onRequest);
afterEach(() => {
  seen.length = 0;
});

async function loggedInContainer() {
  const container = createHttpTestContainer();
  await container.resolve(Tokens.auth).login({ username: 'aras', password: 'Demo1234!' });
  mockAuth.enforced = true;
  seen.length = 0;
  return container;
}

describe('401 → refresh → tekrar (uçtan uca)', () => {
  it('geçerli token ile istek doğrudan 200', async () => {
    const container = await loggedInContainer();

    const accounts = await container.resolve(Tokens.accounts).list();

    expect(accounts.length).toBeGreaterThan(0);
    expect(seen).toEqual(['GET /api/accounts']);
  });

  it('token süresi dolunca: 401 → /auth/refresh → istek yeni token ile tekrarlanır → 200', async () => {
    const container = await loggedInContainer();
    const tokens = container.resolve(Tokens.tokenStore);
    const before = tokens.get();
    mockAuth.validTokens.clear(); // tüm access token'ların süresi doldu

    const accounts = await container.resolve(Tokens.accounts).list();

    expect(accounts.length).toBeGreaterThan(0);
    expect(seen).toEqual(['GET /api/accounts', 'POST /api/auth/refresh', 'GET /api/accounts']);
    expect(tokens.get()).not.toBe(before);
  });

  it('aynı anda 3 istek 401 alırsa TEK refresh yapılır (single-flight)', async () => {
    const container = await loggedInContainer();
    mockAuth.validTokens.clear();
    const accounts = container.resolve(Tokens.accounts);

    await Promise.all([accounts.list(), accounts.summary(), accounts.list()]);

    expect(seen.filter((r) => r === 'POST /api/auth/refresh')).toHaveLength(1);
  });

  it('refresh de başarısızsa istek 401 ile düşer, sonsuz döngü olmaz', async () => {
    const container = await loggedInContainer();
    await container.resolve(Tokens.auth).logout(); // sunucu oturumu kapandı: refresh 401 döner
    mockAuth.enforced = true;
    seen.length = 0;

    await expect(container.resolve(Tokens.accounts).list()).rejects.toMatchObject({ status: 401 });
    expect(seen.filter((r) => r === 'POST /api/auth/refresh')).toHaveLength(1);
  });
});
