import type { AppConfig } from '../config/env';
import { HttpAccountService } from './accounts/AccountService';
import { InMemoryAccountService } from './accounts/InMemoryAccountService';
import { HttpAuthService } from './auth/AuthService';
import { InMemoryAuthService } from './auth/InMemoryAuthService';
import { InMemoryTokenStore } from './auth/TokenStore';
import { ServiceContainer } from './container/ServiceContainer';
import { FetchHttpClient } from './http/FetchHttpClient';
import { Tokens } from './tokens';
import { HttpTransferService } from './transfers/TransferService';
import { InMemoryTransferService } from './transfers/InMemoryTransferService';

/**
 * Composition root: hangi arayüze hangi gerçekleştirmenin bağlanacağına karar verilen TEK yer.
 * (Spring'deki @Configuration + @Bean sınıfının önyüz karşılığı.)
 *
 * - mock: backend yokken sahte servisler (Gün 1–8)
 * - http: gerçek Spring Boot backend'i (Gün 9+), VITE_API_MODE=http
 */
export function createAppContainer(config: AppConfig): ServiceContainer {
  const container = new ServiceContainer()
    .registerValue(Tokens.config, config)
    .register(Tokens.tokenStore, () => new InMemoryTokenStore());

  switch (config.apiMode) {
    case 'http':
      return container
        .register(
          Tokens.http,
          (r) =>
            new FetchHttpClient({
              baseUrl: r.resolve(Tokens.config).apiBaseUrl,
              tokenStore: r.resolve(Tokens.tokenStore),
            }),
        )
        .register(
          Tokens.auth,
          (r) => new HttpAuthService(r.resolve(Tokens.http), r.resolve(Tokens.tokenStore)),
        )
        .register(Tokens.accounts, (r) => new HttpAccountService(r.resolve(Tokens.http)))
        .register(Tokens.transfers, (r) => new HttpTransferService(r.resolve(Tokens.http)));

    case 'mock': {
      const latencyMs = config.mockLatencyMs;
      return container
        .register(
          Tokens.auth,
          (r) => new InMemoryAuthService(r.resolve(Tokens.tokenStore), { latencyMs }),
        )
        .register(Tokens.accounts, () => new InMemoryAccountService({ latencyMs }))
        .register(Tokens.transfers, () => new InMemoryTransferService({ latencyMs }));
    }
  }
}
