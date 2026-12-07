import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterAll, afterEach, beforeAll } from 'vitest';
import { resetDb } from '../mocks/db';
import { mockAuth } from '../mocks/handlers';
import { server } from '../mocks/node';

// Handler'sız bir istek testi sessizce geçirmesin: 'error' ile test patlar.
beforeAll(() => server.listen({ onUnhandledFrame: 'error' }));
afterEach(() => {
  cleanup();
  server.resetHandlers(); // testte server.use ile eklenen stub'lar temizlenir
  resetDb(); // sahte veritabanı başa döner
  mockAuth.enforced = false;
});
afterAll(() => server.close());
