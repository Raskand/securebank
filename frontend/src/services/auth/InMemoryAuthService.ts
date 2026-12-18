import { UserSchema, type LoginRequest, type RegisterRequest, type User } from '../../domain/auth';
import { passwordViolations } from '../../domain/passwordPolicy';
import { ApiError } from '../http/errors';
import { mockSession } from '../../mocks/session';
import { delay } from '../mock/delay';
import type { AuthService, RefreshOutcome } from './AuthService';
import type { TokenStore } from './TokenStore';

const DEMO_USERS: Readonly<Record<string, User>> = {
  aras: UserSchema.parse({
    id: '0a6f1b2c-3d4e-4f50-8a1b-2c3d4e5f6a7b',
    username: 'aras',
    role: 'CUSTOMER',
  }),
  admin: UserSchema.parse({
    id: '9e8d7c6b-5a49-4382-9716-05f4e3d2c1b0',
    username: 'admin',
    role: 'ADMIN',
  }),
};

/** Sahte giriş: kullanıcı adı "aras" ya da "admin", şifre "Demo1234!". */
export class InMemoryAuthService implements AuthService {
  readonly #tokens: TokenStore;
  readonly #latencyMs: number;

  constructor(tokens: TokenStore, options: { latencyMs?: number } = {}) {
    this.#tokens = tokens;
    this.#latencyMs = options.latencyMs ?? 0;
  }

  async login({ username, password }: LoginRequest): Promise<User> {
    await delay(this.#latencyMs);
    const user = DEMO_USERS[username];
    if (!user || password !== 'Demo1234!') {
      throw new ApiError(401, {
        title: 'Kimlik doğrulama gerekli',
        detail: 'Kullanıcı adı veya şifre hatalı.',
        code: 'INVALID_CREDENTIALS',
      });
    }
    mockSession.set(user); // Gün 15: refresh cookie'sinin sahte karşılığı (sayfa yenilenince oturum kalır)
    this.#tokens.set(`mock-token-${user.id}`);
    return user;
  }

  async register({ username, password }: RegisterRequest): Promise<User> {
    await delay(this.#latencyMs);
    const violations = passwordViolations(password, username);
    if (violations.length > 0) {
      throw new ApiError(400, { code: 'WEAK_PASSWORD', errors: { password: violations } });
    }
    if (username.toLowerCase() in DEMO_USERS) {
      throw new ApiError(409, {
        code: 'USERNAME_TAKEN',
        detail: 'Bu kullanıcı adı kullanılamıyor.',
      });
    }
    return UserSchema.parse({
      id: crypto.randomUUID(),
      username: username.toLowerCase(),
      role: 'CUSTOMER',
    });
  }

  async logout(): Promise<void> {
    await delay(this.#latencyMs);
    mockSession.set(null);
    this.#tokens.set(null);
  }

  async currentUser(signal?: AbortSignal): Promise<User> {
    await delay(this.#latencyMs, signal);
    const current = mockSession.get();
    if (!current || !this.#tokens.get()) throw new ApiError(401, { title: 'Oturum açılmamış' });
    return current;
  }

  forgetSession(): void {
    this.#tokens.set(null);
  }

  async refresh(): Promise<RefreshOutcome> {
    await delay(this.#latencyMs);
    const current = mockSession.get();
    if (!current) {
      this.#tokens.set(null);
      return 'expired';
    }
    this.#tokens.set(`mock-token-${current.id}-${String(Date.now())}`);
    return 'refreshed';
  }
}
