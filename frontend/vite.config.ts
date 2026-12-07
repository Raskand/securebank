import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { rmSync } from 'node:fs';
import { defineConfig, type Plugin } from 'vitest/config';

/**
 * public/mockServiceWorker.js geliştirmede gerekli, ama üretim çıktısına (dist/) kopyalanmamalı:
 * sahte backend'in hiçbir parçası prod'a gitmesin (Gün 2 denetimi).
 */
function stripMockWorker(): Plugin {
  return {
    name: 'securebank:strip-mock-worker',
    apply: 'build',
    closeBundle() {
      rmSync('dist/mockServiceWorker.js', { force: true });
    },
  };
}

// https://vite.dev/config/ · https://vitest.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss(), stripMockWorker()],
  server: {
    port: 3000,
    strictPort: true, // 3000 doluysa başka porta kaymasın, hata versin
    // VITE_API_MODE=http iken /api istekleri Spring Boot'a (8080) yönlenir: CORS derdi yok.
    proxy: { '/api': 'http://localhost:8080' },
  },
  preview: { port: 3000, strictPort: true },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts'],
    css: false,
  },
});
