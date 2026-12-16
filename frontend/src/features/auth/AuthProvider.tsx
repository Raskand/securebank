import { useQueryClient } from '@tanstack/react-query';
import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react';
import type { LoginRequest } from '../../domain/auth';
import { useService } from '../../services/container/useService';
import { useAppEvent } from '../../services/events/useAppEvent';
import { Tokens } from '../../services/tokens';
import { clearClientSession } from '../../shared/lib/clearClientSession';
import { AuthContext, type AuthContextValue, type AuthState } from './authContext';

/**
 * Gün 15: oturum durumu (Context). Tek doğruluk kaynağı backend: rol ve kullanıcı `/auth/me`'den ya da login
 * yanıtından gelir; buradaki rol sadece EKRANI şekillendirir (menüde Admin, RoleRoute). Yetki kontrolü backend'de
 * (`@PreAuthorize`); UI'da gizlenen bir uç doğrudan çağrılsa 403 alır.
 *
 * **Access token bellekte** (`TokenStore`), localStorage/sessionStorage'da DEĞİL: XSS ile çalınamaz. Bedeli: sayfa
 * yenilenince bellek boşalır. Bu yüzden açılışta (`checking`) bir kez `/auth/refresh` çağrılır: tarayıcı HttpOnly refresh
 * cookie'sini kendisi gönderir (JavaScript onu göremez), backend yeni access token verir. Cookie yoksa/geçersizse
 * `anonymous` → ProtectedRoute girişe yönlendirir. Gerekçesi README "Oturum stratejisi".
 *
 * 401'deki "tek refresh + bekleyen istek kuyruğu" HTTP katmanında (`refreshOn401Interceptor`, single-flight); refresh de
 * başarısızsa `session:expired` olayı gelir, burada `anonymous: expired`'a geçilir ve ProtectedRoute girişe yönlendirir.
 */
export function AuthProvider({ children }: { children: ReactNode }) {
  const auth = useService(Tokens.auth);
  const queryClient = useQueryClient();
  const [state, setState] = useState<AuthState>({ status: 'checking' });

  useEffect(() => {
    const run = { cancelled: false };
    const controller = new AbortController();
    void (async () => {
      try {
        const restored = await auth.refresh();
        const user = restored ? await auth.currentUser(controller.signal) : null;
        if (!run.cancelled)
          setState(user ? { status: 'authenticated', user } : { status: 'anonymous' });
      } catch {
        if (!run.cancelled) setState({ status: 'anonymous' });
      }
    })();
    return () => {
      run.cancelled = true;
      controller.abort();
    };
  }, [auth]);

  useAppEvent('session:expired', () => {
    setState({ status: 'anonymous', reason: 'expired' });
  });

  const login = useCallback(
    async (request: LoginRequest) => {
      const user = await auth.login(request);
      // Önceki kullanıcının önbelleği yeni oturuma taşınmasın
      clearClientSession(queryClient);
      setState({ status: 'authenticated', user });
      return user;
    },
    [auth, queryClient],
  );

  const logout = useCallback(async () => {
    try {
      await auth.logout(); // backend: jti kara listeye, refresh cookie silinir
    } catch {
      // Sunucu çıkışı başarısız olsa da istemcide oturum kapanır (token bellekten silindi)
    }
    clearClientSession(queryClient);
    setState({ status: 'anonymous' });
  }, [auth, queryClient]);

  const value = useMemo<AuthContextValue>(() => {
    const user = state.status === 'authenticated' ? state.user : null;
    return { state, user, login, logout, hasRole: (role) => user?.role === role };
  }, [state, login, logout]);

  return <AuthContext value={value}>{children}</AuthContext>;
}
