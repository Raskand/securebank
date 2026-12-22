import '@testing-library/jest-dom/vitest';
import { cleanup, configure } from '@testing-library/react';
import { afterAll, afterEach, beforeAll } from 'vitest';
import { resetDb } from '../mocks/db';
import { mockAuth } from '../mocks/handlers';
import { server } from '../mocks/node';

// findBy*/waitFor varsayılanı 1 sn. Lazy route chunk'ı (DataGrid) yavaş CI'da ilk yüklemede bunu aşabiliyor.
configure({ asyncUtilTimeout: 5000 });

// Handler'sız bir istek testi sessizce geçirmesin: 'error' ile test patlar.
beforeAll(() => server.listen({ onUnhandledFrame: 'error' }));
afterEach(() => {
  cleanup();
  server.resetHandlers(); // testte server.use ile eklenen stub'lar temizlenir
  resetDb(); // sahte veritabanı başa döner
  mockAuth.enforced = false;
  mockAuth.validTokens.clear();
  mockAuth.registeredUsers.length = 0; // Gün 13
  mockAuth.loginFailures.clear();
  mockAuth.logoutCalls = 0; // Gün 15
  sessionStorage.clear(); // belirsiz transfer anahtarı (useIdempotencyKey) testler arası sızmasın
  localStorage.clear(); // Gün 20: tema tercihi (mui-mode) testler arası sızmasın
  document.documentElement.className = '';
});
afterAll(() => server.close());
