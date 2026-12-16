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
import type { HttpClient } from '../http/HttpClient';
import type { TokenStore } from './TokenStore';

export interface AuthService {
  login(request: LoginRequest): Promise<User>;
  /** Gün 13: kayıt (201 + kullanıcı). Giriş YAPMAZ: kullanıcı ardından giriş ekranına yönlenir. */
  register(request: RegisterRequest): Promise<User>;
  logout(): Promise<void>;
  currentUser(signal?: AbortSignal): Promise<User>;
  /**
   * HttpOnly refresh cookie ile yeni access token alır. Başarılıysa true.
   * HttpClient'taki 401 interceptor'u çağırır; bileşenler genelde doğrudan çağırmaz.
   */
  refresh(): Promise<boolean>;
}

export class HttpAuthService implements AuthService {
  readonly #http: HttpClient;
  readonly #tokens: TokenStore;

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

  async logout(): Promise<void> {
    try {
      await this.#http.request('POST', Endpoints.auth.logout, { schema: z.undefined() });
    } finally {
      // Sunucu hata verse bile istemcideki token silinir.
      this.#tokens.set(null);
    }
  }

  currentUser(signal?: AbortSignal): Promise<User> {
    return this.#http.request('GET', Endpoints.auth.me, { schema: UserSchema, signal });
  }

  async refresh(): Promise<boolean> {
    try {
      const response = await this.#http.request('POST', Endpoints.auth.refresh, {
        schema: RefreshResponseSchema,
        headers: REFRESH_HEADER,
      });
      this.#tokens.set(response.accessToken);
      return true;
    } catch {
      this.#tokens.set(null);
      return false;
    }
  }
}
