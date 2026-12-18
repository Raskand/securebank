import { ConfigError, type AppConfig } from '../config/env';
import type { RegisterMockServices } from './mockServices';
import { HttpAccountService } from './accounts/AccountService';
import { HttpAuthService } from './auth/AuthService';
import { InMemoryTokenStore } from './auth/TokenStore';
import { ServiceContainer } from './container/ServiceContainer';
import { EventBus, type AppEventMap } from './events/EventBus';
import { FetchHttpClient } from './http/FetchHttpClient';
import {
  authHeaderInterceptor,
  availabilityInterceptor,
  forbiddenInterceptor,
  refreshOn401Interceptor,
  requestMetaInterceptor,
} from './http/interceptors';
import { HttpAdminService } from './admin/AdminService';
import { HttpMarketService } from './market/MarketService';
import { Tokens } from './tokens';
import { HttpFxService } from './fx/FxService';
import { HttpTransferService } from './transfers/TransferService';

/**
 * Composition root: hangi arayüze hangi gerçekleştirmenin bağlanacağına karar verilen TEK yer.
 * (Spring'deki @Configuration + @Bean sınıfının önyüz karşılığı.)
 *
 * - msw : gerçek HTTP katmanı; istekleri Service Worker'daki sahte backend yanıtlar (varsayılan, Gün 2+)
 * - mock: HTTP yok, InMemory servisler (hızlı birim testleri)
 * - http: gerçek Spring Boot backend'i (Gün 9+), API_MODE=http
 */
export interface ContainerOptions {
  /** Sadece `mock` modunda gerekli; geliştirmede dinamik import, testlerde doğrudan verilir. Üretimde yok. */
  registerMock?: RegisterMockServices | undefined;
}

export function createAppContainer(
  config: AppConfig,
  options: ContainerOptions = {},
): ServiceContainer {
  const container = new ServiceContainer()
    .registerValue(Tokens.config, config)
    .register(Tokens.events, () => new EventBus<AppEventMap>())
    .register(Tokens.tokenStore, () => new InMemoryTokenStore());

  switch (config.apiMode) {
    // msw ve http aynı kod yolunu kullanır: fark sadece isteği kimin yanıtladığı (Service Worker mı, Spring mi).
    case 'msw':
    case 'http':
      return container
        .register(Tokens.http, (r) => {
          const events = r.resolve(Tokens.events);
          return new FetchHttpClient({
            baseUrl: config.apiBaseUrl,
            timeoutMs: config.requestTimeoutMs,
            // Sıra önemli: önce header'lar, sonra hata davranışları.
            interceptors: [
              authHeaderInterceptor(r.resolve(Tokens.tokenStore)),
              requestMetaInterceptor(),
              // AuthService de HttpClient'a bağımlı. r.resolve(Tokens.auth) burada HEMEN çağrılsaydı
              // döngü olurdu (CircularDependencyError). Tembel fonksiyon: ilk 401'de çözülür.
              // (Spring'deki @Lazy / ObjectProvider ile aynı fikir.)
              refreshOn401Interceptor({
                refresh: () => r.resolve(Tokens.auth).refresh(),
                events,
                tokens: r.resolve(Tokens.tokenStore),
              }),
              forbiddenInterceptor(events),
              availabilityInterceptor(events),
            ],
          });
        })
        .register(
          Tokens.auth,
          (r) => new HttpAuthService(r.resolve(Tokens.http), r.resolve(Tokens.tokenStore)),
        )
        .register(Tokens.accounts, (r) => new HttpAccountService(r.resolve(Tokens.http)))
        .register(Tokens.transfers, (r) => new HttpTransferService(r.resolve(Tokens.http)))
        .register(Tokens.markets, (r) => new HttpMarketService(r.resolve(Tokens.http)))
        .register(Tokens.admin, (r) => new HttpAdminService(r.resolve(Tokens.http)))
        .register(Tokens.fx, (r) => new HttpFxService(r.resolve(Tokens.http)));

    case 'mock': {
      if (!options.registerMock) {
        throw new ConfigError("'mock' modu için registerMock verilmeli (sadece geliştirme/test)");
      }
      return options.registerMock(container, config.mockLatencyMs);
    }
  }
}
