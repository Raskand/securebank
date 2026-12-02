import { z } from 'zod';

/**
 * Ortam değişkenleri de dışarıdan gelen veri: uygulama açılırken doğrulanır.
 * Yanlış bir VITE_API_MODE değeri sessizce yanlış davranmaz, açılışta anlaşılır bir hatayla patlar.
 */
const EnvSchema = z.object({
  VITE_API_MODE: z.enum(['mock', 'http']).default('mock'),
  VITE_API_BASE_URL: z.string().min(1).default('/api'),
  VITE_MOCK_LATENCY_MS: z.coerce.number().int().min(0).default(300),
});

export type ApiMode = z.infer<typeof EnvSchema>['VITE_API_MODE'];

export interface AppConfig {
  readonly apiMode: ApiMode;
  readonly apiBaseUrl: string;
  readonly mockLatencyMs: number;
}

export function loadConfig(env: Readonly<Record<string, unknown>> = import.meta.env): AppConfig {
  const parsed = EnvSchema.parse(env);
  return {
    apiMode: parsed.VITE_API_MODE,
    apiBaseUrl: parsed.VITE_API_BASE_URL,
    mockLatencyMs: parsed.VITE_MOCK_LATENCY_MS,
  };
}
