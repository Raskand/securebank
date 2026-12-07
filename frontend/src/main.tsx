import '@fontsource-variable/inter';
import './styles/index.css';
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { createBrowserRouter, RouterProvider } from 'react-router';
import { AppProviders } from './AppProviders';
import { loadConfig } from './config/env';
import { createQueryClient } from './lib/queryClient';
import { routes } from './routes';
import { createAppContainer } from './services/createAppContainer';

const config = loadConfig();
const container = createAppContainer(config);
const queryClient = createQueryClient();
const router = createBrowserRouter(routes);

const rootElement = document.getElementById('root');
if (!rootElement) throw new Error('#root bulunamadı');

/** API_MODE=msw ise sahte backend'i (Service Worker) uygulama render edilmeden ÖNCE başlat. */
async function startMockBackend(): Promise<void> {
  if (config.apiMode !== 'msw') return;
  const { worker } = await import('./mocks/browser'); // dinamik import: http modunda bundle'a girmez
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
