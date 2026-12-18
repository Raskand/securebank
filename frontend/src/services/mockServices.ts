import { InMemoryAccountService } from './accounts/InMemoryAccountService';
import { InMemoryAuthService } from './auth/InMemoryAuthService';
import type { ServiceContainer } from './container/ServiceContainer';
import { InMemoryAdminService } from './admin/InMemoryAdminService';
import { InMemoryFxService } from './fx/InMemoryFxService';
import { InMemoryMarketService } from './market/InMemoryMarketService';
import { Tokens } from './tokens';
import { InMemoryTransferService } from './transfers/InMemoryTransferService';

/**
 * `mock` modunun servisleri (HTTP'siz, InMemory). AYRI MODÜL olmasının sebebi: createAppContainer bunları statik import
 * etseydi demo şifresi ve seed verisi ÜRETİM bundle'ına girerdi (Gün 2 denetimi sonrası build çıktısında görüldü).
 * Bu modülü sadece geliştirme (main.tsx, dinamik import, `import.meta.env.DEV` dalı) ve testler yükler.
 */
export function registerMockServices(
  container: ServiceContainer,
  latencyMs: number,
): ServiceContainer {
  return container
    .register(
      Tokens.auth,
      (r) => new InMemoryAuthService(r.resolve(Tokens.tokenStore), { latencyMs }),
    )
    .register(Tokens.accounts, () => new InMemoryAccountService({ latencyMs }))
    .register(Tokens.transfers, () => new InMemoryTransferService({ latencyMs }))
    .register(Tokens.markets, () => new InMemoryMarketService({ latencyMs }))
    .register(Tokens.admin, (r) => new InMemoryAdminService(r.resolve(Tokens.accounts)))
    .register(Tokens.fx, () => new InMemoryFxService({ latencyMs }));
}

export type RegisterMockServices = typeof registerMockServices;
