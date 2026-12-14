/// <reference types="vite/client" />

/** .env dosyalarındaki (build zamanı) değişkenlerin tipleri; doğrulama config/env.ts'te. */
interface ImportMetaEnv {
  readonly VITE_API_MODE?: 'msw' | 'mock' | 'http';
  /** Gün 8: 'true' → msw, 'false' → http (gerçek backend) */
  readonly VITE_USE_MOCKS?: 'true' | 'false';
  readonly VITE_API_BASE_URL?: string;
  readonly VITE_MOCK_LATENCY_MS?: string;
  readonly VITE_REQUEST_TIMEOUT_MS?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}

/** public/config.js'in tanımladığı çalışma zamanı yapılandırması. */
interface Window {
  /** Anahtarlar config/env.ts'teki RuntimeConfig ile aynı; değerler orada doğrulanır. */
  __APP_CONFIG__?: Partial<Record<string, string>>;
}
