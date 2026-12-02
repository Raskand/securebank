import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

// https://vite.dev/config/ · https://vitest.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss()],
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
