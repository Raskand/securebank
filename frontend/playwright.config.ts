import { defineConfig, devices } from '@playwright/test';

/**
 * Gün 16: tarayıcıda smoke testi. Vitest + jsdom gerçek tarayıcı değildir (CSS yok, yerleşim yok, Service Worker yok);
 * bu test uygulamayı Vite geliştirme sunucusunda, MSW sahte backend'iyle (Service Worker) gerçek Chromium'da açar.
 *
 * Yerelde Playwright'ın kendi Chromium'u yoksa: PW_CHROMIUM_PATH=/yol/chrome npm run e2e
 */
const PORT = 3100;
const executablePath = process.env.PW_CHROMIUM_PATH;

export default defineConfig({
  testDir: './playwright',
  timeout: 60_000,
  forbidOnly: !!process.env.CI,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [['list'], ['html', { open: 'never' }]] : 'list',
  use: {
    baseURL: `http://localhost:${String(PORT)}`,
    locale: 'tr-TR',
    trace: 'retain-on-failure',
    ...(executablePath ? { launchOptions: { executablePath } } : {}),
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: {
    command: `npm run dev -- --port ${String(PORT)}`,
    url: `http://localhost:${String(PORT)}`,
    reuseExistingServer: !process.env.CI,
    timeout: 120_000,
  },
});
