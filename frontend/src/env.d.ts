/// <reference types="vite/client" />

/** .env dosyalarındaki değişkenlerin tipleri; çalışma zamanı doğrulaması config/env.ts'te. */
interface ImportMetaEnv {
  readonly VITE_API_MODE?: 'mock' | 'http';
  readonly VITE_API_BASE_URL?: string;
  readonly VITE_MOCK_LATENCY_MS?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
