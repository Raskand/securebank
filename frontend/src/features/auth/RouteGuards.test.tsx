import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider, useLocation } from 'react-router';
import { describe, expect, it, vi } from 'vitest';
import { AuthContext, type AuthContextValue, type AuthState } from './authContext';
import { ProtectedRoute, RoleRoute } from './RouteGuards';

/**
 * Gün 16: rota korumaları tek başına. AuthProvider ve HTTP yok; bağlam değeri elle veriliyor, böylece her oturum
 * durumu (checking / anonymous / unavailable / authenticated + rol) tek satırla kurulup bileşenin TEK sorumluluğu
 * sınanıyor: ne render ediliyor, nereye yönlendiriliyor. Akışın tamamı (refresh, interceptor) session.test.tsx'te.
 */
const ARAS = {
  id: '0a6f1b2c-3d4e-4f50-8a1b-2c3d4e5f6a7b',
  username: 'aras',
  role: 'CUSTOMER',
} as const;
const ADMIN = {
  id: '1b7f2c3d-4e5f-4a61-9b2c-3d4e5f6a7b8c',
  username: 'yonetici',
  role: 'ADMIN',
} as const;

function auth(state: AuthState, retry = vi.fn()): AuthContextValue {
  const user = state.status === 'authenticated' ? state.user : null;
  return {
    state,
    user,
    login: vi.fn(),
    logout: vi.fn(),
    retry,
    hasRole: (role) => user?.role === role,
  };
}

/** Girişe gelen state'i görünür kıl: yönlendirmenin taşıdığı veri de sözleşmenin parçası */
function LoginProbe() {
  const location = useLocation();
  return <p>Giriş ekranı · {JSON.stringify(location.state)}</p>;
}

function renderAt(path: string, value: AuthContextValue) {
  const router = createMemoryRouter(
    [
      {
        element: <ProtectedRoute />,
        children: [
          { path: '/accounts', element: <p>Hesaplarım içeriği</p> },
          {
            element: <RoleRoute role="ADMIN" />,
            children: [{ path: '/admin', element: <p>Yönetici içeriği</p> }],
          },
        ],
      },
      { path: '/login', element: <LoginProbe /> },
      { path: '/forbidden', element: <p>403 sayfası</p> },
    ],
    { initialEntries: [path] },
  );
  render(
    <AuthContext value={value}>
      <RouterProvider router={router} />
    </AuthContext>,
  );
  return router;
}

describe('ProtectedRoute', () => {
  it('oturum kontrol edilirken içerik de yönlendirme de yok, bekleme göstergesi var', () => {
    const router = renderAt('/accounts', auth({ status: 'checking' }));

    expect(screen.getByRole('status')).toHaveTextContent('Oturum kontrol ediliyor');
    expect(screen.queryByText('Hesaplarım içeriği')).not.toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/accounts');
  });

  it('oturum yoksa girişe; gidilmek istenen adres (sorgu dahil) state.from’da', () => {
    const router = renderAt('/accounts?hesap=1', auth({ status: 'anonymous' }));

    expect(router.state.location.pathname).toBe('/login');
    expect(router.state.location.state).toEqual({ from: '/accounts?hesap=1' });
    expect(screen.queryByText('Hesaplarım içeriği')).not.toBeInTheDocument();
  });

  it('oturum süresi dolduysa sebep de girişe taşınır', () => {
    const router = renderAt('/accounts', auth({ status: 'anonymous', reason: 'expired' }));

    expect(router.state.location.state).toEqual({ from: '/accounts', reason: 'expired' });
  });

  it('sunucuya ulaşılamıyorsa girişe ATMAZ; tekrar dene çalışır', async () => {
    const retry = vi.fn();
    const router = renderAt('/accounts', auth({ status: 'unavailable' }, retry));

    expect(screen.getByRole('alert')).toHaveTextContent('Sunucuya ulaşılamıyor');
    expect(router.state.location.pathname).toBe('/accounts');
    await userEvent.click(screen.getByRole('button', { name: 'Tekrar dene' }));
    expect(retry).toHaveBeenCalledOnce();
  });

  it('oturum açıksa içerik görünür', () => {
    renderAt('/accounts', auth({ status: 'authenticated', user: ARAS }));

    expect(screen.getByText('Hesaplarım içeriği')).toBeInTheDocument();
  });
});

describe('RoleRoute', () => {
  it('CUSTOMER admin sayfasına giremez → 403 sayfası (içerik hiç render edilmez)', () => {
    const router = renderAt('/admin', auth({ status: 'authenticated', user: ARAS }));

    expect(router.state.location.pathname).toBe('/forbidden');
    expect(screen.getByText('403 sayfası')).toBeInTheDocument();
    expect(screen.queryByText('Yönetici içeriği')).not.toBeInTheDocument();
  });

  it('ADMIN girer', () => {
    renderAt('/admin', auth({ status: 'authenticated', user: ADMIN }));

    expect(screen.getByText('Yönetici içeriği')).toBeInTheDocument();
  });

  it('oturum yoksa önce kimlik: 403 değil girişe (koruma sırası ProtectedRoute → RoleRoute)', () => {
    const router = renderAt('/admin', auth({ status: 'anonymous' }));

    expect(router.state.location.pathname).toBe('/login');
    expect(router.state.location.state).toEqual({ from: '/admin' });
  });
});
