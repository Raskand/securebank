import CircularProgress from '@mui/material/CircularProgress';
import { Navigate, Outlet, useLocation } from 'react-router';
import type { Role } from '../../domain/auth';
import { useAuth } from './authContext';

/** Oturum geri yüklenirken (açılıştaki refresh) tam ekran bekleme; içerik ve yönlendirme yanıp sönmesin. */
function SessionCheck() {
  return (
    <div className="grid min-h-dvh place-items-center" role="status" aria-live="polite">
      <div className="flex flex-col items-center gap-3 text-fg-muted">
        <CircularProgress size={32} aria-hidden />
        <span className="text-sm">Oturum kontrol ediliyor…</span>
      </div>
    </div>
  );
}

/**
 * Gün 15: oturum açılmadıysa girişe yönlendirir; gidilmek istenen adres `state.from`'da, girişten sonra oraya dönülür.
 * Bu bir KULLANICI DENEYİMİ önlemi: asıl koruma backend'de (token'sız istek 401).
 */
export function ProtectedRoute() {
  const { state } = useAuth();
  const location = useLocation();
  if (state.status === 'checking') return <SessionCheck />;
  if (state.status === 'anonymous') {
    return (
      <Navigate
        to="/login"
        replace
        state={{
          from: `${location.pathname}${location.search}`,
          ...(state.reason ? { reason: state.reason } : {}),
        }}
      />
    );
  }
  return <Outlet />;
}

/**
 * Gün 15: rol gerektiren sayfalar (ADMIN). Yetkisi yoksa 403 sayfası. Menüde de gizlenir, ama gizlemek güvenlik
 * değildir: backend `@PreAuthorize` ile ayrıca reddeder.
 */
export function RoleRoute({ role }: { role: Role }) {
  const { hasRole } = useAuth();
  return hasRole(role) ? <Outlet /> : <Navigate to="/forbidden" replace />;
}
