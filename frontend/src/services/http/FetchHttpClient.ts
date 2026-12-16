import { ApiError, ContractError, NetworkError, ProblemDetailSchema } from './errors';
import type {
  DownloadedFile,
  DownloadOptions,
  HttpClient,
  HttpInterceptor,
  HttpMethod,
  OutgoingRequest,
  QueryParams,
  RequestOptions,
} from './HttpClient';

export interface FetchHttpClientOptions {
  baseUrl: string;
  /** Sırayla çalışır: auth header, request id, 401 refresh, 403, 503 ... */
  interceptors?: readonly HttpInterceptor[] | undefined;
  /** Varsayılan zaman aşımı (ms). Bankacılıkta asılı kalan istek, çift gönderime davetiyedir. */
  timeoutMs?: number | undefined;
  /** Testte sahte fetch vermek için. */
  fetchFn?: typeof fetch | undefined;
  /** İstek kimliği üretici (testte sabit değer için). */
  newRequestId?: (() => string) | undefined;
}

const DEFAULT_TIMEOUT_MS = 15_000;
const MAX_ATTEMPTS = 2; // ilk deneme + interceptor'un istediği en fazla 1 tekrar

/**
 * fetch sarmalayıcısı (maistro-ui'deki BaseService + ServiceMethodWrapper'ın tipli, Promise tabanlı karşılığı).
 * Tek yerde: interceptor zinciri, zaman aşımı, ProblemDetail → ApiError, zod ile yanıt doğrulama.
 */
export class FetchHttpClient implements HttpClient {
  readonly #baseUrl: string;
  readonly #interceptors: readonly HttpInterceptor[];
  readonly #timeoutMs: number;
  readonly #fetch: typeof fetch;
  readonly #newRequestId: () => string;

  constructor({
    baseUrl,
    interceptors = [],
    timeoutMs,
    fetchFn,
    newRequestId,
  }: FetchHttpClientOptions) {
    this.#baseUrl = baseUrl.replace(/\/+$/, '');
    this.#interceptors = interceptors;
    this.#timeoutMs = timeoutMs ?? DEFAULT_TIMEOUT_MS;
    this.#fetch = fetchFn ?? globalThis.fetch.bind(globalThis);
    this.#newRequestId = newRequestId ?? (() => crypto.randomUUID());
  }

  async request<T>(method: HttpMethod, path: string, options: RequestOptions<T>): Promise<T> {
    const response = await this.#send(method, path, options, 'application/json');
    const payload = await readJson(response);
    const result = options.schema.safeParse(payload);
    if (!result.success) {
      throw new ContractError(`${method} ${path}`, result.error.issues);
    }
    return result.data;
  }

  async download(
    method: HttpMethod,
    path: string,
    options: DownloadOptions = {},
  ): Promise<DownloadedFile> {
    const response = await this.#send(method, path, options, '*/*');
    return {
      blob: await response.blob(),
      fileName: parseFileName(response.headers.get('Content-Disposition')),
      contentType: response.headers.get('Content-Type') ?? undefined,
    };
  }

  /** İsteği gönderir; 2xx ise Response'u döner, değilse uygun AppError fırlatır. */
  async #send(
    method: HttpMethod,
    path: string,
    options: DownloadOptions,
    accept: string,
  ): Promise<Response> {
    const url = this.#buildUrl(path, options.query);
    const id = this.#newRequestId();

    for (let attempt = 0; ; attempt++) {
      const headers = new Headers({ Accept: accept });
      if (options.idempotencyKey) headers.set('Idempotency-Key', options.idempotencyKey);
      if (options.body !== undefined) headers.set('Content-Type', 'application/json');
      for (const [name, value] of Object.entries(options.headers ?? {})) headers.set(name, value);

      const outgoing: OutgoingRequest = { id, method, path, url, headers, attempt };
      for (const interceptor of this.#interceptors) interceptor.beforeRequest?.(outgoing);

      const response = await this.#fetchWithTimeout(url, {
        method,
        headers,
        credentials: 'include', // HttpOnly refresh cookie gitsin
        body: options.body === undefined ? null : JSON.stringify(options.body),
        signal: options.signal,
        timeoutMs: options.timeoutMs ?? this.#timeoutMs,
      });

      const summary = { status: response.status, ok: response.ok };
      for (const interceptor of this.#interceptors) interceptor.afterResponse?.(summary, outgoing);

      if (response.ok) return response;

      const problem = ProblemDetailSchema.safeParse(await readJson(response));
      const error = new ApiError(response.status, problem.success ? problem.data : {});

      let retry = false;
      for (const interceptor of this.#interceptors) {
        if (!interceptor.onError) continue;
        if ((await interceptor.onError(error, outgoing)) === 'retry') retry = true;
      }
      if (!retry || attempt + 1 >= MAX_ATTEMPTS) throw error;
    }
  }

  async #fetchWithTimeout(
    url: string,
    init: Omit<RequestInit, 'signal'> & { signal: AbortSignal | undefined; timeoutMs: number },
  ): Promise<Response> {
    const { signal: external, timeoutMs, ...rest } = init;
    const controller = new AbortController();
    let timedOut = false;
    const timer = setTimeout(() => {
      timedOut = true;
      controller.abort();
    }, timeoutMs);
    const onExternalAbort = () => controller.abort(external?.reason);
    if (external?.aborted) controller.abort(external.reason);
    else external?.addEventListener('abort', onExternalAbort, { once: true });

    try {
      return await this.#fetch(url, { ...rest, signal: controller.signal });
    } catch (cause) {
      // Kullanıcı/TanStack Query iptal ettiyse hatayı olduğu gibi bırak (hata mesajı gösterilmez).
      if (external?.aborted) throw cause;
      throw new NetworkError(cause, { timedOut });
    } finally {
      clearTimeout(timer);
      external?.removeEventListener('abort', onExternalAbort);
    }
  }

  #buildUrl(path: string, query: QueryParams | undefined): string {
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

/** Content-Disposition: attachment; filename="dekont.pdf"; filename*=UTF-8''dekont%C3%BC.pdf */
export function parseFileName(header: string | null): string | undefined {
  if (!header) return undefined;
  const star = /filename\*\s*=\s*(?:UTF-8'')?([^;]+)/i.exec(header)?.[1];
  if (star) return decodeURIComponent(star.trim().replace(/^"|"$/g, ''));
  return /filename\s*=\s*"?([^";]+)"?/i.exec(header)?.[1]?.trim();
}
