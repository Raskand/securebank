import type { z } from 'zod';

export type HttpMethod = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';

export interface RequestOptions<T> {
  /** Yanıt bu şemayla doğrulanır; dönen değerin tipi şemadan gelir (cast yok). */
  schema: z.ZodType<T>;
  body?: unknown;
  query?: Readonly<Record<string, string | number | boolean | undefined>> | undefined;
  /** Para hareketi gibi tekrarlanmaması gereken POST'larda: Idempotency-Key header'ı. */
  idempotencyKey?: string | undefined;
  signal?: AbortSignal | undefined;
}

/** Bileşenler ve servisler bu arayüze bağımlıdır, fetch'e değil. */
export interface HttpClient {
  request<T>(method: HttpMethod, path: string, options: RequestOptions<T>): Promise<T>;
}
