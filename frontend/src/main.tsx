import '@fontsource-variable/inter';
import './styles/index.css';
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { createBrowserRouter, RouterProvider } from 'react-router';
import { AppProviders } from './AppProviders';
import { loadConfig } from './config/env';
import { createQueryClient } from './shared/lib/queryClient';
import { routes } from './routes';
import { createAppContainer } from './services/createAppContainer';

const config = loadConfig();
// mock modu servisleri sadece geliştirmede ve dinamik import ile: üretim bundle'ına girmez
const registerMock =
  import.meta.env.DEV && config.apiMode === 'mock'
    ? (await import('./services/mockServices')).registerMockServices
    : undefined;
const container = createAppContainer(config, { registerMock });
const queryClient = createQueryClient();
const router = createBrowserRouter(routes);

const rootElement = document.getElementById('root');
if (!rootElement) throw new Error('#root bulunamadı');

/**
 * API_MODE=msw ise sahte backend'i (Service Worker) uygulama render edilmeden ÖNCE başlat.
 * `import.meta.env.DEV` derleme zamanı sabitidir: üretim build'inde bu dal ölü koddur, Vite `mocks/` chunk'ını
 * (seed verisi, demo şifreleri) HİÇ üretmez. (Gün 2 denetimi: sahte backend prod bundle'ına girmemeli.)
 */
async function startMockBackend(): Promise<void> {
  if (!import.meta.env.DEV || config.apiMode !== 'msw') return;
  const { worker } = await import('./mocks/browser');
  await worker.start({ onUnhandledFrame: 'bypass', quiet: true });
}

await startMockBackend();

createRoot(rootElement).render(
  <StrictMode>
    <AppProviders container={container} queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>
  </StrictMode>,
);
