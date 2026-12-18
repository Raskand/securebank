import type { RefreshOutcome } from '../auth/AuthService';
import type { TokenStore } from '../auth/TokenStore';
import type { AppEventBus, AppEventMap } from '../events/EventBus';
import { NO_REFRESH_PATHS } from './endpoints';
import type { HttpInterceptor } from './HttpClient';

/** Authorization: Bearer <access token>. Token her denemede yeniden okunur (refresh sonrası doğru token). */
export function authHeaderInterceptor(tokens: TokenStore): HttpInterceptor {
  return {
    name: 'auth-header',
    beforeRequest(request) {
      const token = tokens.get();
      if (token) request.headers.set('Authorization', `Bearer ${token}`);
    },
  };
}

/**
 * Her isteğe X-Request-Id ve dil bilgisi.
 * Backend bu id'yi log'lara (MDC) yazar: kullanıcı "hata aldım" dediğinde önyüz ve backend
 * log'ları bu id ile eşleştirilir. Tekrar denemede aynı id kalır (aynı mantıksal istek).
 */
export function requestMetaInterceptor(options: { language?: string } = {}): HttpInterceptor {
  return {
    name: 'request-meta',
    beforeRequest(request) {
      request.headers.set('X-Request-Id', request.id);
      request.headers.set('Accept-Language', options.language ?? 'tr-TR');
    },
  };
}

/**
 * 401 → access token'ı yenile → isteği BİR kez tekrarla. Yenileme başarısızsa 'session:expired'.
 *
 * Single-flight: aynı anda 5 istek 401 alırsa 5 kez refresh çağrılmaz; ilk çağrının Promise'i
 * paylaşılır, hepsi onu bekler. (Refresh token rotation'da ikinci refresh, ilkinin ürettiği
 * token'ı geçersiz kılabileceği için bu kritik.)
 *
 * maistro-ui'deki `config._retry` bayrağının karşılığı `request.attempt`.
 */
export function refreshOn401Interceptor(options: {
  /** Tembel (lazy) çağrı: container'da AuthService ↔ HttpClient döngüsünü kırar. */
  refresh: () => Promise<RefreshOutcome>;
  events: AppEventBus;
  /** Yeni bir token yazılınca (login, refresh) "oturum düştü" bayrağı sıfırlanır. */
  tokens?: TokenStore | undefined;
}): HttpInterceptor {
  let inFlight: Promise<RefreshOutcome | 'error'> | null = null;
  /**
   * Oturum düştü olayı bir "patlamada" TEK kez yayınlanır. Aynı anda 5 istek 401 alıp refresh de başarısız olursa
   * 5 kez değil 1 kez login'e yönlendirilir ve tek bildirim gösterilir.
   * Bayrak YENİ BİR OTURUMDA sıfırlanır: token store'a token yazılınca (login ya da başarılı refresh). Gün 1 denetimi:
   * önceden sadece başarılı refresh sıfırlıyordu; login → tekrar oturum düşmesi durumunda olay hiç yayınlanmıyordu.
   */
  let expiredAnnounced = false;
  options.tokens?.subscribe(() => {
    if (options.tokens?.get()) expiredAnnounced = false;
  });

  const announceExpired = (reason: AppEventMap['session:expired']['reason']) => {
    if (expiredAnnounced) return;
    expiredAnnounced = true;
    options.events.emit('session:expired', { reason });
  };

  /** Gün 15 fix: 'error' = refresh yapılamadı (ağ, 5xx); oturum bitti DEĞİL, kullanıcı girişe atılmaz. */
  const refreshOnce = (): Promise<RefreshOutcome | 'error'> => {
    inFlight ??= options
      .refresh()
      .catch((): 'error' => 'error')
      .then((ok) => {
        if (ok === 'refreshed') expiredAnnounced = false;
        return ok;
      })
      .finally(() => {
        inFlight = null;
      });
    return inFlight;
  };

  return {
    name: 'refresh-on-401',
    async onError(error, request) {
      if (error.status !== 401) return 'continue';
      if (NO_REFRESH_PATHS.has(request.path)) return 'continue'; // login/refresh/logout'un kendisi
      if (request.attempt > 0) {
        // Yeni token ile tekrar denendi ve yine 401: oturum gerçekten geçersiz.
        announceExpired('retry-unauthorized');
        return 'continue';
      }

      // Gün 15 fix-3 denetimi (Gün 16'da): token'la giden istek 401 aldı ama oturum bu arada unutuldu (başka
      // sekmede çıkış/giriş duyurusu). Refresh yapılmaz: cookie artık başka bir oturumun olabilir ve eski istek
      // onun adına tekrarlanırdı (ör. bekleyen bir transfer). Oturum zaten kapandı, ayrıca "sona erdi" denmez.
      const sentWithToken = request.headers.has('Authorization');
      if (sentWithToken && options.tokens && !options.tokens.get()) return 'continue';

      const refreshed = await refreshOnce();
      if (refreshed === 'refreshed') {
        // Refresh sonrası da: yanıt beklenirken oturum unutulduysa servis token yazmamıştır
        if (sentWithToken && options.tokens && !options.tokens.get()) return 'continue';
        return 'retry';
      }
      // Geçici kesinti: asıl 401 çağırana gider (ekrandaki "tekrar dene"), oturum kapatılmaz.
      // Gün 17: 'superseded' = oturum bu arada bilerek kapandı/değişti; "sona erdi" denmez, istek tekrarlanmaz.
      if (refreshed === 'error' || refreshed === 'superseded') return 'continue';
      announceExpired('refresh-failed');
      return 'continue';
    },
  };
}

/** 403 → merkezi bildirim. Çağıran kod yine ApiError alır; sadece kullanıcıya haber verilir. */
export function forbiddenInterceptor(events: AppEventBus): HttpInterceptor {
  return {
    name: 'forbidden',
    onError(error, request) {
      if (error.status === 403) {
        events.emit('api:forbidden', {
          message: error.problem.detail ?? 'Bu işlem için yetkin yok.',
          path: request.path,
        });
      }
      return 'continue';
    },
  };
}

/** 503 → "servis erişilemiyor" bandı; servis tekrar yanıt verince band kalkar. */
export function availabilityInterceptor(events: AppEventBus): HttpInterceptor {
  let available = true;
  return {
    name: 'availability',
    afterResponse(response) {
      const nowAvailable = response.status !== 503;
      if (nowAvailable !== available) {
        available = nowAvailable;
        events.emit('api:availability', { available });
      }
    },
  };
}
