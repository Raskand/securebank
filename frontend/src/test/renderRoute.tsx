import { render } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { AppProviders } from '../AppProviders';
import { createQueryClient } from '../shared/lib/queryClient';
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
};

/** Verilen adresi gerçek route ağacıyla, tarayıcı olmadan ve temiz bir önbellekle render eder. */
export function renderRoute(path: string, { container = createTestContainer() }: Options = {}) {
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  const queryClient = createQueryClient();
  return {
    router,
    services: container,
    ...render(
      <AppProviders container={container} queryClient={queryClient}>
        <RouterProvider router={router} />
      </AppProviders>,
    ),
  };
}
