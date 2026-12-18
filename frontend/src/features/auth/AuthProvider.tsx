import { useQueryClient } from '@tanstack/react-query';
import { useCallback, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import type { LoginRequest } from '../../domain/auth';
import { useService } from '../../services/container/useService';
import { useAppEvent } from '../../services/events/useAppEvent';
import { Tokens } from '../../services/tokens';
import { clearClientSession } from '../../shared/lib/clearClientSession';
import { isAppError } from '../../services/http/errors';
import { openAuthChannel } from './authBroadcast';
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
  // "Tekrar dene" açılıştaki kontrolü yeniden çalıştırır (effect bağımlılığı)
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const run = { cancelled: false };
    const controller = new AbortController();
    void (async () => {
      try {
        const restored = (await auth.refresh()) === 'refreshed';
        const user = restored ? await auth.currentUser(controller.signal) : null;
        if (!run.cancelled)
          setState(user ? { status: 'authenticated', user } : { status: 'anonymous' });
      } catch (error) {
        // Gün 15 fix-2: /auth/me 401 = oturum yok (sunucuya ulaşıldı); "Sunucuya ulaşılamıyor" değil.
        // fix-3: refresh az önce başarılıydı, yani oturum VARDI; interceptor 'session:expired' de yayınladı.
        // reason'sız yazsaydık "Oturumunuz sona erdi" mesajı kaybolurdu.
        if (isAppError(error) && error.kind === 'api' && error.status === 401) {
          if (!run.cancelled) setState({ status: 'anonymous', reason: 'expired' });
          return;
        }
        // Gün 15 fix: ağ/5xx "oturum yok" değil; cookie hâlâ geçerli olabilir. Girişe atmak yerine "tekrar dene"
        if (!run.cancelled) setState({ status: 'unavailable' });
      }
    })();
    return () => {
      run.cancelled = true;
      controller.abort();
    };
  }, [auth, attempt]);

  const retry = useCallback(() => {
    setState({ status: 'checking' });
    setAttempt((n) => n + 1);
  }, []);

  // Gün 15 fix-2: diğer sekmelerdeki çıkış/giriş. Aynı kullanıcının yeniden girişi oturumu değiştirmez.
  const currentUserId = state.status === 'authenticated' ? state.user.id : null;
  const channelRef = useRef<ReturnType<typeof openAuthChannel> | null>(null);
  const userIdRef = useRef(currentUserId);
  useEffect(() => {
    userIdRef.current = currentUserId;
  }, [currentUserId]);
  useEffect(() => {
    const channel = openAuthChannel((message) => {
      const mine = userIdRef.current;
      if (!mine) return;
      if (message.type === 'login' && message.userId === mine) return;
      auth.forgetSession();
      clearClientSession(queryClient);
      setState({ status: 'anonymous', reason: 'elsewhere' });
    });
    channelRef.current = channel;
    return () => {
      channel.close();
      channelRef.current = null;
    };
  }, [auth, queryClient]);

  useAppEvent('session:expired', () => {
    setState({ status: 'anonymous', reason: 'expired' });
  });

  const login = useCallback(
    async (request: LoginRequest) => {
      const user = await auth.login(request);
      // Önceki kullanıcının önbelleği yeni oturuma taşınmasın
      clearClientSession(queryClient);
      setState({ status: 'authenticated', user });
      channelRef.current?.post({ type: 'login', userId: user.id });
      return user;
    },
    [auth, queryClient],
  );

  /**
   * Gün 15 fix: çıkış başarısızsa HATA FIRLATIR ve oturum açık kalır; çağıran ("Çıkış yap" menüsü) kullanıcıya söyler.
   * Önceden hata yutulup çıkılmış gibi davranılıyordu: HttpOnly cookie tarayıcıda kalırsa, ortak bilgisayarda sonraki
   * kişi sayfayı yenileyince önceki kullanıcının oturumu açılırdı.
   */
  const logout = useCallback(async () => {
    await auth.logout(); // backend: oturum (sid) ve jti kara listeye, refresh cookie silinir
    clearClientSession(queryClient);
    setState({ status: 'anonymous' });
    channelRef.current?.post({ type: 'logout' });
  }, [auth, queryClient]);

  const value = useMemo<AuthContextValue>(() => {
    const user = state.status === 'authenticated' ? state.user : null;
    return { state, user, login, logout, retry, hasRole: (role) => user?.role === role };
  }, [state, login, logout, retry]);

  return <AuthContext value={value}>{children}</AuthContext>;
}
