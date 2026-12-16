import type { ComponentType } from 'react';
import { Navigate, type RouteObject } from 'react-router';
import { AppLayout } from './layouts/AppLayout';
import { ProtectedRoute, RoleRoute } from './features/auth/RouteGuards';
import { AuthLayout } from './layouts/AuthLayout';
import { AccountsPage } from './pages/AccountsPage';
import { NotFoundPage } from './pages/NotFoundPage';
import { RouteErrorPage } from './shared/system/RouteErrorPage';

/**
 * Route ağacı ayrı bir dizi olarak tutuluyor ki testlerde createMemoryRouter ile
 * aynı ağaç, tarayıcı olmadan kullanılabilsin.
 *
 * Gün 10: route bazlı code splitting. İlk ekran (Hesaplarım) ve layout'lar ana bundle'da: en sık açılan sayfa için ek
 * bir istek beklenmesin. Diğer sayfalar `lazy`: kullanıcı o sayfaya gidince ayrı bir chunk olarak indirilir.
 * `errorElement`: sayfa render'ında hata ya da chunk yüklenemezse (yeni sürüm sonrası eski sekme) beyaz ekran yerine
 * RouteErrorPage.
 */
const page =
  <K extends string>(load: () => Promise<Record<K, ComponentType>>, name: K) =>
  async () => ({ Component: (await load())[name] });

export const routes: RouteObject[] = [
  {
    element: <AuthLayout />,
    errorElement: <RouteErrorPage />,
    children: [
      { path: '/login', lazy: page(() => import('./pages/LoginPage'), 'LoginPage') },
      { path: '/register', lazy: page(() => import('./pages/RegisterPage'), 'RegisterPage') },
    ],
  },
  {
    // Gün 15: oturum yoksa girişe (ProtectedRoute), /admin sadece ADMIN (RoleRoute)
    element: <ProtectedRoute />,
    errorElement: <RouteErrorPage />,
    children: [
      {
        element: <AppLayout />,
        children: [
          { path: '/', element: <Navigate to="/accounts" replace /> },
          { path: '/accounts', element: <AccountsPage /> },
          {
            path: '/accounts/:iban',
            // DataGrid (~600 kB) sadece bu ekranda
            lazy: page(() => import('./pages/AccountDetailPage'), 'AccountDetailPage'),
          },
          { path: '/transfer', lazy: page(() => import('./pages/TransferPage'), 'TransferPage') },
          {
            path: '/transfer/:id/otp',
            lazy: page(() => import('./pages/TransferOtpPage'), 'TransferOtpPage'),
          },
          {
            path: '/transfer/:id/receipt',
            lazy: page(() => import('./pages/TransferReceiptPage'), 'TransferReceiptPage'),
          },
          {
            element: <RoleRoute role="ADMIN" />,
            children: [
              { path: '/admin', lazy: page(() => import('./pages/AdminPage'), 'AdminPage') },
            ],
          },
        ],
      },
    ],
  },
  { path: '/forbidden', lazy: page(() => import('./pages/ForbiddenPage'), 'ForbiddenPage') },
  {
    path: '/unavailable',
    lazy: page(() => import('./pages/ServiceUnavailablePage'), 'ServiceUnavailablePage'),
  },
  { path: '*', element: <NotFoundPage /> },
];
