import type { z } from 'zod';
import type { ApiError } from './errors';

export type HttpMethod = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';

export type QueryParams = Readonly<Record<string, string | number | boolean | undefined>>;

interface BaseRequestOptions {
  body?: unknown;
  query?: QueryParams | undefined;
  /** Para hareketi gibi tekrarlanmaması gereken POST'larda: Idempotency-Key header'ı. */
  idempotencyKey?: string | undefined;
  signal?: AbortSignal | undefined;
  /** Bu istek için zaman aşımı (ms); verilmezse istemcinin varsayılanı. */
  timeoutMs?: number | undefined;
  /** Gün 15: isteğe özel ek başlıklar (ör. refresh'in CSRF başlığı). */
  headers?: Readonly<Record<string, string>> | undefined;
}

export interface RequestOptions<T> extends BaseRequestOptions {
  /** Yanıt bu şemayla doğrulanır; dönen değerin tipi şemadan gelir (cast yok). */
  schema: z.ZodType<T>;
}

export type DownloadOptions = BaseRequestOptions;

export interface DownloadedFile {
  blob: Blob;
  /** Content-Disposition'dan; yoksa undefined. */
  fileName: string | undefined;
  contentType: string | undefined;
}

/** Bileşenler ve servisler bu arayüze bağımlıdır, fetch'e değil. */
export interface HttpClient {
  request<T>(method: HttpMethod, path: string, options: RequestOptions<T>): Promise<T>;
  /** Dekont PDF'i gibi ikili dosyalar (maistro-ui'deki callGetBlob/callPostBlob karşılığı). */
  download(method: HttpMethod, path: string, options?: DownloadOptions): Promise<DownloadedFile>;
}

/** Interceptor'ların gördüğü giden istek. headers değiştirilebilir. */
export interface OutgoingRequest {
  /** Mantıksal isteğin kimliği: tekrar denemede de aynı kalır (X-Request-Id). */
  readonly id: string;
  readonly method: HttpMethod;
  readonly path: string;
  readonly url: string;
  readonly headers: Headers;
  /** 0: ilk deneme, 1: interceptor'un istediği tekrar. */
  readonly attempt: number;
}

export type ErrorDecision = 'retry' | 'continue';

/**
 * axios interceptor'larının tipli, sıralı karşılığı.
 * - beforeRequest: her denemeden önce (yenilenen token tekrar denemede de doğru eklenir)
 * - afterResponse: her yanıttan sonra (2xx ya da değil)
 * - onError: 2xx dışı yanıtta. 'retry' dönen olursa istek BİR kez tekrarlanır.
 */
export interface HttpInterceptor {
  readonly name: string;
  beforeRequest?(request: OutgoingRequest): void;
  afterResponse?(response: { status: number; ok: boolean }, request: OutgoingRequest): void;
  onError?(error: ApiError, request: OutgoingRequest): ErrorDecision | Promise<ErrorDecision>;
}
