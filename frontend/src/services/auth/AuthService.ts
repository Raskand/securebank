import { z } from 'zod';
import {
  LoginResponseSchema,
  RefreshResponseSchema,
  UserSchema,
  type LoginRequest,
  type RegisterRequest,
  type User,
} from '../../domain/auth';
import { Endpoints, REFRESH_HEADER } from '../http/endpoints';
import { ApiError } from '../http/errors';
import type { HttpClient } from '../http/HttpClient';
import type { TokenStore } from './TokenStore';

/**
 * Gün 17 (Gün 16 denetimi, Sorun 2): refresh sonucu üç değer. Önceden iki farklı durum `false`'tu:
 * - 'expired': oturum gerçekten bitti (sunucu 401) → "Oturumunuz sona erdi" ve giriş ekranı.
 * - 'superseded': istek yoldayken oturum bu sekmede kapandı ya da değişti (çıkış, başka sekmeden duyuru, yeni giriş).
 *   Kullanıcıya "sona erdi" denmez: oturumu bilerek kapatan zaten kendisi (ya da diğer sekme) ve ekran ona göre değişti.
 */
export type RefreshOutcome = 'refreshed' | 'expired' | 'superseded';

export interface AuthService {
  login(request: LoginRequest): Promise<User>;
  /** Gün 13: kayıt (201 + kullanıcı). Giriş YAPMAZ: kullanıcı ardından giriş ekranına yönlenir. */
  register(request: RegisterRequest): Promise<User>;
  logout(): Promise<void>;
  currentUser(signal?: AbortSignal): Promise<User>;
  /**
   * HttpOnly refresh cookie ile yeni access token alır. Sonuç: {@link RefreshOutcome}.
   * Gün 15 fix: ağ hatası, zaman aşımı ve 5xx 'expired' DEĞİL, hata olarak fırlatılır: geçici bir kesinti "oturumun
   * bitti" sayılıp kullanıcı girişe atılmasın (cookie hâlâ geçerli olabilir).
   */
  refresh(): Promise<RefreshOutcome>;

  /**
   * Gün 15 fix-2: sunucuya gitmeden bu sekmenin oturumunu unut (token ve kullanıcı). Başka bir sekmede çıkış ya da
   * başka bir kullanıcıyla giriş duyulunca çağrılır; sunucu tarafındaki iptali o sekme zaten yaptı.
   */
  forgetSession(): void;
}

export class HttpAuthService implements AuthService {
  readonly #http: HttpClient;
  readonly #tokens: TokenStore;
  #inFlight: Promise<RefreshOutcome> | null = null;
  /**
   * Gün 15 fix-2: bu sekmenin oturumundaki kullanıcı. Refresh cookie'si tarayıcının tüm sekmelerinde ORTAK: başka bir
   * sekmede çıkılıp başka biri girerse, bu sekmenin refresh'i YENİ kullanıcının token'ını alır. Kimlik eşleşmezse token
   * kabul edilmez (başlıkta eski kullanıcı yazarken yeni kullanıcı adına işlem yapılmasın).
   */
  #userId: string | null = null;
  /**
   * Gün 15 fix-3 (denetim): oturum sürümü. Giriş, çıkış ve `forgetSession` artırır. Yoldaki bir refresh, başladığı
   * sürüm artık geçerli değilse (arada başka sekmeden çıkış/giriş duyuruldu) token YAZMAZ. Kimlik karşılaştırması tek
   * başına yetmiyordu: `forgetSession` `#userId`'yi null yapınca kontrol atlanıyordu.
   */
  #generation = 0;

  constructor(http: HttpClient, tokens: TokenStore) {
    this.#http = http;
    this.#tokens = tokens;
  }

  forgetSession(): void {
    this.#generation += 1;
    this.#tokens.set(null);
    this.#userId = null;
  }

  async login(request: LoginRequest): Promise<User> {
    const response = await this.#http.request('POST', Endpoints.auth.login, {
      body: request,
      schema: LoginResponseSchema,
    });
    this.#generation += 1;
    this.#tokens.set(response.accessToken);
    this.#userId = response.user.id;
    return response.user;
  }

  register(request: RegisterRequest): Promise<User> {
    return this.#http.request('POST', Endpoints.auth.register, {
      body: request,
      schema: UserSchema,
    });
  }

  /**
   * Gün 15 fix: başarısız çıkış BAŞARILI GİBİ yapılmaz. HttpOnly refresh cookie'sini JavaScript silemez; sunucu iptal
   * etmediyse ortak bilgisayarda sonraki kişi sayfayı yenileyince oturum geri gelirdi. Hata çağırana fırlatılır.
   */
  async logout(): Promise<void> {
    await this.#http.request('POST', Endpoints.auth.logout, { schema: z.undefined() });
    this.#generation += 1;
    this.#tokens.set(null);
    this.#userId = null;
  }

  async currentUser(signal?: AbortSignal): Promise<User> {
    const user = await this.#http.request('GET', Endpoints.auth.me, { schema: UserSchema, signal });
    this.#userId ??= user.id; // açılışta (refresh → me) oturumun sahibi burada öğrenilir
    return user;
  }

  /**
   * Gün 15 fix: TEK UÇUŞ (single-flight), servis seviyesinde. Refresh token tek kullanımlık (backend Lua: oku + sil, tek atomik adım): aynı
   * cookie'yle aynı anda giden iki istekten biri 401 alır ve yanıtı kazananın yeni cookie'sini silebilir. Bu çağrı
   * açılıştaki AuthProvider'dan (StrictMode'da dev'de İKİ kez) ve 401 interceptor'undan gelebilir; hepsi aynı Promise'i
   * bekler. Sekmeler arası: Web Locks (`navigator.locks`) ile sıraya girer, sıradaki sekme yeni cookie'yle gider.
   * Web Locks yalnızca güvenli bağlamda (HTTPS, localhost) var, jsdom'da yok: yoksa kilitsiz çağrılır.
   */
  refresh(): Promise<RefreshOutcome> {
    // Gün 16 (fix-3 denetimi): sürüm ve kullanıcı ÇAĞRI anında okunur; Web Locks sırasında beklerken oturum
    // unutulursa, kilit alındığında okunan sürüm zaten yeni olurdu ve koruma işlemezdi.
    const generation = this.#generation;
    const expectedUser = this.#userId;
    this.#inFlight ??= withRefreshLock(() => this.#doRefresh(generation, expectedUser)).finally(
      () => {
        this.#inFlight = null;
      },
    );
    return this.#inFlight;
  }

  /** @param generation / expectedUser: refresh İSTENDİĞİ andaki oturum; arada değişirse yanıt eski oturuma ait */
  async #doRefresh(generation: number, expectedUser: string | null): Promise<RefreshOutcome> {
    try {
      const response = await this.#http.request('POST', Endpoints.auth.refresh, {
        schema: RefreshResponseSchema,
        headers: REFRESH_HEADER,
      });
      if (generation !== this.#generation) return 'superseded'; // oturum bu sırada kapatıldı/değişti: token yazılmaz
      if (expectedUser && response.user && response.user.id !== expectedUser) {
        // Cookie artık başka bir kullanıcının (başka sekmede çıkış + giriş). Bu sekmenin oturumu bitti.
        this.#tokens.set(null);
        this.#userId = null;
        return 'superseded';
      }
      this.#tokens.set(response.accessToken);
      return 'refreshed';
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        if (generation !== this.#generation) return 'superseded'; // bu arada yeni oturum açıldıysa ona dokunma
        this.#tokens.set(null); // oturum gerçekten bitti
        this.#userId = null;
        return 'expired';
      }
      throw error; // ağ, zaman aşımı, 5xx: oturum bitti DEĞİL
    }
  }
}

/** Sekmeler arası refresh kilidi; Web Locks yoksa (jsdom, http) doğrudan çalıştırır. */
function withRefreshLock<T>(task: () => Promise<T>): Promise<T> {
  const locks = typeof navigator === 'undefined' ? undefined : navigator.locks;
  return locks ? locks.request('securebank-refresh', task) : task();
}
