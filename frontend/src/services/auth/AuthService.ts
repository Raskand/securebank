import { z } from 'zod';
import { LoginResponseSchema, UserSchema, type LoginRequest, type User } from '../../domain/auth';
import type { HttpClient } from '../http/HttpClient';
import type { TokenStore } from './TokenStore';

export interface AuthService {
  login(request: LoginRequest): Promise<User>;
  logout(): Promise<void>;
  currentUser(signal?: AbortSignal): Promise<User>;
}

export class HttpAuthService implements AuthService {
  readonly #http: HttpClient;
  readonly #tokens: TokenStore;

  constructor(http: HttpClient, tokens: TokenStore) {
    this.#http = http;
    this.#tokens = tokens;
  }

  async login(request: LoginRequest): Promise<User> {
    const response = await this.#http.request('POST', '/auth/login', {
      body: request,
      schema: LoginResponseSchema,
    });
    this.#tokens.set(response.accessToken);
    return response.user;
  }

  async logout(): Promise<void> {
    try {
      await this.#http.request('POST', '/auth/logout', { schema: z.undefined() });
    } finally {
      // Sunucu hata verse bile istemcideki token silinir.
      this.#tokens.set(null);
    }
  }

  currentUser(signal?: AbortSignal): Promise<User> {
    return this.#http.request('GET', '/auth/me', { schema: UserSchema, signal });
  }
}
