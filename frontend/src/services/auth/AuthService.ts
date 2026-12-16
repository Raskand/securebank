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

export interface AuthService {
  login(request: LoginRequest): Promise<User>;
  /** Gün 13: kayıt (201 + kullanıcı). Giriş YAPMAZ: kullanıcı ardından giriş ekranına yönlenir. */
  register(request: RegisterRequest): Promise<User>;
  logout(): Promise<void>;
  currentUser(signal?: AbortSignal): Promise<User>;
  /**
   * HttpOnly refresh cookie ile yeni access token alır. true: yenilendi; false: oturum yok/bitti (401).
   * Gün 15 fix: ağ hatası, zaman aşımı ve 5xx `false` DEĞİL, hata olarak fırlatılır: geçici bir kesinti "oturumun
   * bitti" sayılıp kullanıcı girişe atılmasın (cookie hâlâ geçerli olabilir).
   */
  refresh(): Promise<boolean>;
}

export class HttpAuthService implements AuthService {
  readonly #http: HttpClient;
  readonly #tokens: TokenStore;
  #inFlight: Promise<boolean> | null = null;

  constructor(http: HttpClient, tokens: TokenStore) {
    this.#http = http;
    this.#tokens = tokens;
  }

  async login(request: LoginRequest): Promise<User> {
    const response = await this.#http.request('POST', Endpoints.auth.login, {
      body: request,
      schema: LoginResponseSchema,
    });
    this.#tokens.set(response.accessToken);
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
    this.#tokens.set(null);
  }

  currentUser(signal?: AbortSignal): Promise<User> {
    return this.#http.request('GET', Endpoints.auth.me, { schema: UserSchema, signal });
  }

  /**
   * Gün 15 fix: TEK UÇUŞ (single-flight), servis seviyesinde. Refresh token tek kullanımlık (backend GETDEL): aynı
   * cookie'yle aynı anda giden iki istekten biri 401 alır ve yanıtı kazananın yeni cookie'sini silebilir. Bu çağrı
   * açılıştaki AuthProvider'dan (StrictMode'da dev'de İKİ kez) ve 401 interceptor'undan gelebilir; hepsi aynı Promise'i
   * bekler. Sekmeler arası: Web Locks (`navigator.locks`) ile sıraya girer, sıradaki sekme yeni cookie'yle gider.
   * Web Locks yalnızca güvenli bağlamda (HTTPS, localhost) var, jsdom'da yok: yoksa kilitsiz çağrılır.
   */
  refresh(): Promise<boolean> {
    this.#inFlight ??= withRefreshLock(() => this.#doRefresh()).finally(() => {
      this.#inFlight = null;
    });
    return this.#inFlight;
  }

  async #doRefresh(): Promise<boolean> {
    try {
      const response = await this.#http.request('POST', Endpoints.auth.refresh, {
        schema: RefreshResponseSchema,
        headers: REFRESH_HEADER,
      });
      this.#tokens.set(response.accessToken);
      return true;
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        this.#tokens.set(null); // oturum gerçekten bitti
        return false;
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
