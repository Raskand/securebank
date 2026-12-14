import { z } from 'zod';

/**
 * Yapılandırma iki kaynaktan gelir, sonraki öncekini ezer:
 *  1. Build zamanı: import.meta.env (VITE_*), `npm run build` sırasında koda gömülür.
 *  2. Çalışma zamanı: window.__APP_CONFIG__ (public/config.js). Docker/Kubernetes'te konteyner
 *     açılırken ortam değişkenlerinden üretilir.
 *
 * Neden ikisi? "Build once, deploy many": aynı imaj test, UAT ve prod'a yeniden build edilmeden
 * gider; sadece config.js değişir. (maistro-ui'deki envHelper'ın çözdüğü ihtiyaç.)
 *
 * Ortam değişkenleri de dışarıdan gelen veri: zod ile doğrulanır, yanlış değer açılışta patlar.
 */
const ConfigSchema = z.object({
  /**
   * - msw  (varsayılan, geliştirme): gerçek HTTP katmanı + Service Worker'daki sahte backend
   * - mock : HTTP hiç yok, InMemory servisler (birim testleri)
   * - http : gerçek Spring Boot backend'i (Gün 9+)
   */
  API_MODE: z.enum(['msw', 'mock', 'http']).optional(),
  /**
   * Gün 8: kısa yol. `true` → msw (sahte backend), `false` → http (gerçek Spring Boot).
   * API_MODE verilmişse o kazanır; ikisi çelişirse (USE_MOCKS=false + API_MODE=msw) açılışta hata.
   */
  USE_MOCKS: z.enum(['true', 'false']).optional(),
  API_BASE_URL: z.string().min(1).default('/api'),
  MOCK_LATENCY_MS: z.coerce.number().int().min(0).default(300),
  REQUEST_TIMEOUT_MS: z.coerce.number().int().positive().default(15_000),
});

export type ApiMode = NonNullable<z.infer<typeof ConfigSchema>['API_MODE']>;

export interface AppConfig {
  readonly apiMode: ApiMode;
  readonly apiBaseUrl: string;
  readonly mockLatencyMs: number;
  readonly requestTimeoutMs: number;
}

/** Runtime config'in anahtarları (VITE_ öneki olmadan). */
export type RuntimeConfig = Partial<Record<keyof z.input<typeof ConfigSchema>, string>>;

/** VITE_API_MODE → API_MODE; VITE_ önekli olmayanlar (MODE, DEV ...) alınmaz. */
function fromViteEnv(env: Readonly<Record<string, unknown>>): Record<string, unknown> {
  const result: Record<string, unknown> = {};
  for (const [key, value] of Object.entries(env)) {
    if (key.startsWith('VITE_') && value !== '' && value !== undefined) {
      result[key.slice('VITE_'.length)] = value;
    }
  }
  return result;
}

/** Boş string'ler "ayarlanmamış" sayılır (config.js şablonu boş bırakılabilsin). */
function withoutEmpty(runtime: RuntimeConfig | undefined): Record<string, string> {
  const result: Record<string, string> = {};
  for (const [key, value] of Object.entries(runtime ?? {})) {
    if (value) result[key] = value;
  }
  return result;
}

export class ConfigError extends Error {
  override readonly name = 'ConfigError';
}

/**
 * FAIL-CLOSED varsayılan (Gün 2 denetimi): mod verilmezse geliştirmede `msw`, ÜRETİM build'inde `http`.
 * Üretimde `msw`/`mock` açıkça istense bile reddedilir: Docker'da bir ortam değişkeni unutuldu diye kullanıcıya
 * sahte bakiye gösterilmesi ya da sahte transferin "başarılı" görünmesi kabul edilemez.
 */
export function loadConfig(
  buildEnv: Readonly<Record<string, unknown>> = import.meta.env,
  runtime: RuntimeConfig | undefined = typeof window === 'undefined'
    ? undefined
    : window.__APP_CONFIG__,
  isDev: boolean = import.meta.env.DEV,
): AppConfig {
  const parsed = ConfigSchema.parse({ ...fromViteEnv(buildEnv), ...withoutEmpty(runtime) });
  const fromUseMocks =
    parsed.USE_MOCKS === undefined ? undefined : parsed.USE_MOCKS === 'true' ? 'msw' : 'http';
  if (
    parsed.API_MODE &&
    fromUseMocks &&
    (parsed.API_MODE === 'http') !== (fromUseMocks === 'http')
  ) {
    throw new ConfigError(
      `VITE_USE_MOCKS=${parsed.USE_MOCKS ?? ''} ile VITE_API_MODE=${parsed.API_MODE} çelişiyor; birini kaldır`,
    );
  }
  const apiMode = parsed.API_MODE ?? fromUseMocks ?? (isDev ? 'msw' : 'http');
  if (!isDev && apiMode !== 'http') {
    throw new ConfigError(`Üretim build'i yalnız 'http' modunda çalışır (istenen: '${apiMode}')`);
  }
  return {
    apiMode,
    apiBaseUrl: parsed.API_BASE_URL,
    mockLatencyMs: parsed.MOCK_LATENCY_MS,
    requestTimeoutMs: parsed.REQUEST_TIMEOUT_MS,
  };
}
