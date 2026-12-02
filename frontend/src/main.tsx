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

const container = createAppContainer(loadConfig());
const queryClient = createQueryClient();
const router = createBrowserRouter(routes);

const rootElement = document.getElementById('root');
if (!rootElement) throw new Error('#root bulunamadı');

createRoot(rootElement).render(
  <StrictMode>
    <AppProviders container={container} queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>
  </StrictMode>,
);
