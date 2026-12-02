import type { TokenStore } from '../auth/TokenStore';
import { ApiError, ContractError, NetworkError, ProblemDetailSchema } from './errors';
import type { HttpClient, HttpMethod, RequestOptions } from './HttpClient';

export interface FetchHttpClientOptions {
  baseUrl: string;
  tokenStore: TokenStore;
  /** Testte sahte fetch vermek için. */
  fetchFn?: typeof fetch | undefined;
}

/**
 * fetch sarmalayıcısı. Tek yerde:
 * - Authorization: Bearer <access token> (token bellekte, localStorage'da değil)
 * - Idempotency-Key header'ı
 * - 2xx dışı yanıtları ProblemDetail → ApiError'a çevirme
 * - Yanıtı zod şemasıyla doğrulama (sözleşme kırılırsa ContractError)
 */
export class FetchHttpClient implements HttpClient {
  readonly #baseUrl: string;
  readonly #tokenStore: TokenStore;
  readonly #fetch: typeof fetch;

  constructor({ baseUrl, tokenStore, fetchFn }: FetchHttpClientOptions) {
    this.#baseUrl = baseUrl.replace(/\/+$/, '');
    this.#tokenStore = tokenStore;
    this.#fetch = fetchFn ?? globalThis.fetch.bind(globalThis);
  }

  async request<T>(method: HttpMethod, path: string, options: RequestOptions<T>): Promise<T> {
    const url = this.#buildUrl(path, options.query);
    const headers = new Headers({ Accept: 'application/json' });

    const token = this.#tokenStore.get();
    if (token) headers.set('Authorization', `Bearer ${token}`);
    if (options.idempotencyKey) headers.set('Idempotency-Key', options.idempotencyKey);

    const init: RequestInit = { method, headers, credentials: 'include' };
    if (options.body !== undefined) {
      headers.set('Content-Type', 'application/json');
      init.body = JSON.stringify(options.body);
    }
    if (options.signal) init.signal = options.signal;

    let response: Response;
    try {
      response = await this.#fetch(url, init);
    } catch (cause) {
      throw new NetworkError(cause);
    }

    const payload: unknown = await readJson(response);

    if (!response.ok) {
      const parsed = ProblemDetailSchema.safeParse(payload);
      throw new ApiError(response.status, parsed.success ? parsed.data : {});
    }

    const result = options.schema.safeParse(payload);
    if (!result.success) {
      throw new ContractError(`${method} ${path}`, result.error.issues);
    }
    return result.data;
  }

  #buildUrl(path: string, query: RequestOptions<unknown>['query']): string {
    const url = `${this.#baseUrl}${path.startsWith('/') ? path : `/${path}`}`;
    if (!query) return url;
    const params = new URLSearchParams();
    for (const [key, value] of Object.entries(query)) {
      if (value !== undefined) params.set(key, String(value));
    }
    const qs = params.toString();
    return qs ? `${url}?${qs}` : url;
  }
}

/** 204 / boş gövde → undefined; JSON değilse → undefined (ProblemDetail yoksa ApiError yine oluşur). */
async function readJson(response: Response): Promise<unknown> {
  if (response.status === 204) return undefined;
  const text = await response.text();
  if (!text) return undefined;
  try {
    return JSON.parse(text) as unknown;
  } catch {
    return undefined;
  }
}
