import { describe, expect, it, vi } from 'vitest';
import { z } from 'zod';
import { InMemoryTokenStore } from '../auth/TokenStore';
import { ApiError, ContractError, NetworkError } from './errors';
import { FetchHttpClient } from './FetchHttpClient';

const PingSchema = z.object({ ok: z.boolean() });

function setup(response: Response | Error) {
  const fetchFn = vi.fn<typeof fetch>(() =>
    response instanceof Error ? Promise.reject(response) : Promise.resolve(response),
  );
  const tokenStore = new InMemoryTokenStore();
  const http = new FetchHttpClient({ baseUrl: '/api/', tokenStore, fetchFn });
  return { http, fetchFn, tokenStore };
}

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

describe('FetchHttpClient', () => {
  it('yanıtı şemayla doğrular; token ve idempotency header’larını ekler', async () => {
    const { http, fetchFn, tokenStore } = setup(json({ ok: true }));
    tokenStore.set('abc');

    const result = await http.request('POST', '/transfers', {
      schema: PingSchema,
      body: { amount: '10.00' },
      idempotencyKey: 'key-1',
    });

    expect(result).toEqual({ ok: true });
    const [url, init] = fetchFn.mock.calls[0] ?? [];
    expect(url).toBe('/api/transfers');
    const headers = new Headers(init?.headers);
    expect(headers.get('Authorization')).toBe('Bearer abc');
    expect(headers.get('Idempotency-Key')).toBe('key-1');
    expect(headers.get('Content-Type')).toBe('application/json');
  });

  it('2xx dışı yanıtı ProblemDetail ile ApiError’a çevirir', async () => {
    const { http } = setup(
      json({ title: 'Yetersiz bakiye', status: 409, code: 'INSUFFICIENT_BALANCE' }, 409),
    );

    const error = await http.request('GET', '/x', { schema: PingSchema }).catch((e: unknown) => e);

    expect(error).toBeInstanceOf(ApiError);
    expect(error).toMatchObject({ status: 409, problem: { code: 'INSUFFICIENT_BALANCE' } });
  });

  it('sözleşmeye uymayan gövde ContractError verir', async () => {
    const { http } = setup(json({ ok: 'evet' }));
    await expect(http.request('GET', '/x', { schema: PingSchema })).rejects.toBeInstanceOf(
      ContractError,
    );
  });

  it('ağ hatası NetworkError verir', async () => {
    const { http } = setup(new TypeError('Failed to fetch'));
    await expect(http.request('GET', '/x', { schema: PingSchema })).rejects.toBeInstanceOf(
      NetworkError,
    );
  });
});
