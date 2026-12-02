import { describe, expect, it, vi } from 'vitest';
import { z } from 'zod';
import { InMemoryTokenStore } from '../auth/TokenStore';
import { ApiError, ContractError, NetworkError } from './errors';
import { FetchHttpClient, parseFileName } from './FetchHttpClient';
import { authHeaderInterceptor, requestMetaInterceptor } from './interceptors';

const PingSchema = z.object({ ok: z.boolean() });

export const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

function setup(...responses: (Response | Error)[]) {
  const fetchFn = vi.fn<typeof fetch>(() => {
    const next = responses.shift() ?? json({ ok: true });
    return next instanceof Error ? Promise.reject(next) : Promise.resolve(next);
  });
  const tokenStore = new InMemoryTokenStore();
  const http = new FetchHttpClient({
    baseUrl: '/api/',
    fetchFn,
    newRequestId: () => 'req-1',
    interceptors: [authHeaderInterceptor(tokenStore), requestMetaInterceptor()],
  });
  return { http, fetchFn, tokenStore };
}

const headersOf = (fetchFn: ReturnType<typeof setup>['fetchFn'], call = 0) =>
  new Headers(fetchFn.mock.calls[call]?.[1]?.headers);

describe('FetchHttpClient', () => {
  it('yanıtı şemayla doğrular; token, idempotency, request-id ve dil header’larını ekler', async () => {
    const { http, fetchFn, tokenStore } = setup(json({ ok: true }));
    tokenStore.set('abc');

    const result = await http.request('POST', '/transfers', {
      schema: PingSchema,
      body: { amount: '10.00' },
      idempotencyKey: 'key-1',
    });

    expect(result).toEqual({ ok: true });
    expect(fetchFn.mock.calls[0]?.[0]).toBe('/api/transfers');
    const headers = headersOf(fetchFn);
    expect(headers.get('Authorization')).toBe('Bearer abc');
    expect(headers.get('Idempotency-Key')).toBe('key-1');
    expect(headers.get('Content-Type')).toBe('application/json');
    expect(headers.get('X-Request-Id')).toBe('req-1');
    expect(headers.get('Accept-Language')).toBe('tr-TR');
  });

  it('query parametrelerini ekler, undefined olanları atlar', async () => {
    const { http, fetchFn } = setup(json({ ok: true }));
    await http.request('GET', '/x', { schema: PingSchema, query: { page: 2, q: undefined } });
    expect(fetchFn.mock.calls[0]?.[0]).toBe('/api/x?page=2');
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

  it('zaman aşımında timedOut=true olan NetworkError verir', async () => {
    const fetchFn = vi.fn<typeof fetch>(
      (_url, init) =>
        new Promise((_resolve, reject) => {
          init?.signal?.addEventListener('abort', () => {
            reject(new DOMException('aborted', 'AbortError'));
          });
        }),
    );
    const http = new FetchHttpClient({ baseUrl: '/api', fetchFn, timeoutMs: 20 });
    const error = await http
      .request('GET', '/slow', { schema: PingSchema })
      .catch((e: unknown) => e);
    expect(error).toBeInstanceOf(NetworkError);
    expect(error).toMatchObject({ timedOut: true });
  });

  it('download: blob ve Content-Disposition’dan dosya adını döner', async () => {
    const { http } = setup(
      new Response('PDF', {
        headers: {
          'Content-Type': 'application/pdf',
          'Content-Disposition': `attachment; filename*=UTF-8''dekont-%C3%BC.pdf`,
        },
      }),
    );
    const file = await http.download('GET', '/transfers/1/receipt.pdf');
    expect(file.fileName).toBe('dekont-ü.pdf');
    expect(file.contentType).toBe('application/pdf');
    expect(await file.blob.text()).toBe('PDF');
  });
});

describe('parseFileName', () => {
  it.each([
    ['attachment; filename="dekont.pdf"', 'dekont.pdf'],
    ['attachment; filename=dekont.pdf', 'dekont.pdf'],
    [null, undefined],
  ])('%s → %s', (header, expected) => {
    expect(parseFileName(header)).toBe(expected);
  });
});
