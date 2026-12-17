import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { existsSync, rmSync } from 'node:fs';
import { resolve } from 'node:path';
import { defineConfig, type Plugin } from 'vitest/config';

/**
 * public/mockServiceWorker.js geliştirmede gerekli, ama üretim çıktısına (dist/) kopyalanmamalı:
 * sahte backend'in hiçbir parçası prod'a gitmesin (Gün 2 denetimi).
 */
function stripMockWorker(): Plugin {
  let outFile = '';
  return {
    name: 'securebank:strip-mock-worker',
    apply: 'build',
    // Göreli 'dist/' yerine çözümlenmiş outDir: outDir değişse ya da build başka cwd'den çalışsa da doğru dosya silinir
    configResolved(config) {
      outFile = resolve(config.root, config.build.outDir, 'mockServiceWorker.js');
    },
    closeBundle() {
      rmSync(outFile, { force: true });
      // Sessizce boşa düşmesin: silinemediyse build kırılsın
      if (existsSync(outFile))
        throw new Error(`mockServiceWorker.js üretim çıktısında kaldı: ${outFile}`);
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
    // Gün 16: playwright/*.spec.ts tarayıcıda koşar (npm run e2e), Vitest'e girmesin
    include: ['src/**/*.test.{ts,tsx}'],
    css: false,
    // Gün 6: `npm run test:coverage` → coverage/index.html. Eşik altında komut hata verir (JaCoCo check'in karşılığı).
    coverage: {
      provider: 'v8',
      reporter: ['text-summary', 'html'],
      // Bileşen ve ekran kodu: sayfalar, özellikler, ortak bileşenler, layout'lar
      include: ['src/{pages,features,shared,layouts}/**/*.tsx'],
      exclude: ['src/**/*.test.tsx'],
      thresholds: { lines: 60, statements: 60 },
    },
  },
});
