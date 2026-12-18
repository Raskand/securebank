import type { AppConfig } from '../config/env';
import type { AccountService } from './accounts/AccountService';
import type { AuthService } from './auth/AuthService';
import type { TokenStore } from './auth/TokenStore';
import { createToken } from './container/token';
import type { AppEventBus } from './events/EventBus';
import type { AdminService } from './admin/AdminService';
import type { HttpClient } from './http/HttpClient';
import type { MarketService } from './market/MarketService';
import type { FxService } from './fx/FxService';
import type { TransferService } from './transfers/TransferService';

/** Uygulamadaki tüm servis anahtarları tek yerde. */
export const Tokens = {
  config: createToken<AppConfig>('AppConfig'),
  events: createToken<AppEventBus>('AppEventBus'),
  tokenStore: createToken<TokenStore>('TokenStore'),
  http: createToken<HttpClient>('HttpClient'),
  auth: createToken<AuthService>('AuthService'),
  accounts: createToken<AccountService>('AccountService'),
  transfers: createToken<TransferService>('TransferService'),
  markets: createToken<MarketService>('MarketService'),
  admin: createToken<AdminService>('AdminService'),
  /** Gün 17 */
  fx: createToken<FxService>('FxService'),
} as const;
