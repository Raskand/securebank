import { render } from '@testing-library/react';
import { StrictMode } from 'react';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { AppProviders } from '../AppProviders';
import { createQueryClient } from '../shared/lib/queryClient';
import { seedUsers } from '../mocks/data';
import { mockSession } from '../mocks/session';
import { routes } from '../routes';
import type { ServiceContainer } from '../services/container/ServiceContainer';
import { createAppContainer } from '../services/createAppContainer';
import { registerMockServices } from '../services/mockServices';

/** Testlerde: sahte servisler, gecikmesiz. */
export function createTestContainer(): ServiceContainer {
  return createAppContainer(
    {
      apiMode: 'mock',
      apiBaseUrl: '/api',
      mockLatencyMs: 0,
      requestTimeoutMs: 1000,
    },
    { registerMock: registerMockServices },
  );
}

/**
 * HTTP modunda container: servisler gerçek FetchHttpClient ile MSW'ye (test/setup.ts'teki node sunucusu) gider.
 * Transfer gibi sözleşmenin (ProblemDetail, Idempotency-Key, durum kodları) uçtan uca sınanması gereken ekranlar için.
 */
export function createHttpTestContainer(): ServiceContainer {
  return createAppContainer({
    apiMode: 'http',
    apiBaseUrl: 'http://localhost/api',
    mockLatencyMs: 0,
    requestTimeoutMs: 2000,
  });
}

type Options = {
  /** Belirli bir servisi değiştirmek için: createTestContainer().createScope().registerValue(...) */
  container?: ServiceContainer;
  /**
   * Gün 15: açılıştaki oturum (refresh cookie'sinin sahte karşılığı). Varsayılan demo müşteri 'aras': korumalı
   * sayfalar doğrudan açılır. `null`: oturum yok (ProtectedRoute girişe yönlendirir). 'admin': yönetici.
   */
  session?: keyof typeof SESSION_USERS | null;
  /** Gün 15 fix: React.StrictMode altında (dev'deki gibi effect'ler iki kez çalışır) */
  strict?: boolean;
};

const SESSION_USERS = {
  aras: seedUsers[0],
  admin: seedUsers[1],
} as const;

/** Verilen adresi gerçek route ağacıyla, tarayıcı olmadan ve temiz bir önbellekle render eder. */
export function renderRoute(
  path: string,
  { container = createTestContainer(), session = 'aras', strict = false }: Options = {},
) {
  const seed = session === null ? null : SESSION_USERS[session];
  mockSession.set(seed ? { id: seed.id, username: seed.username, role: seed.role } : null);
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  const queryClient = createQueryClient();
  const tree = (
    <AppProviders container={container} queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>
  );
  return {
    router,
    services: container,
    ...render(strict ? <StrictMode>{tree}</StrictMode> : tree),
  };
}
