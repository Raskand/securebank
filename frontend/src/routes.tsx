import { Navigate, type RouteObject } from 'react-router';
import { AppLayout } from './layouts/AppLayout';
import { AuthLayout } from './layouts/AuthLayout';
import { AccountsPage } from './pages/AccountsPage';
import { AdminPage } from './pages/AdminPage';
import { LoginPage } from './pages/LoginPage';
import { NotFoundPage } from './pages/NotFoundPage';
import { RegisterPage } from './pages/RegisterPage';
import { TransferOtpPage } from './pages/TransferOtpPage';
import { TransferPage } from './pages/TransferPage';
import { TransferReceiptPage } from './pages/TransferReceiptPage';

/**
 * Route ağacı ayrı bir dizi olarak tutuluyor ki testlerde createMemoryRouter ile
 * aynı ağaç, tarayıcı olmadan kullanılabilsin.
 */
export const routes: RouteObject[] = [
  {
    element: <AuthLayout />,
    children: [
      { path: '/login', element: <LoginPage /> },
      { path: '/register', element: <RegisterPage /> },
    ],
  },
  {
    element: <AppLayout />,
    children: [
      { path: '/', element: <Navigate to="/accounts" replace /> },
      { path: '/accounts', element: <AccountsPage /> },
      {
        path: '/accounts/:iban',
        // DataGrid (~600 kB) sadece bu ekranda: route seviyesinde lazy ile ana bundle'dan ayrılır
        lazy: async () => ({
          Component: (await import('./pages/AccountDetailPage')).AccountDetailPage,
        }),
      },
      { path: '/transfer', element: <TransferPage /> },
      { path: '/transfer/:id/otp', element: <TransferOtpPage /> },
      { path: '/transfer/:id/receipt', element: <TransferReceiptPage /> },
      { path: '/admin', element: <AdminPage /> },
    ],
  },
  { path: '*', element: <NotFoundPage /> },
];
