import { AccountSchema, type Account } from '../../domain/account';
import { AdminAccountListSchema, type AdminAccount } from '../../domain/admin';
import { Endpoints } from '../http/endpoints';
import type { HttpClient } from '../http/HttpClient';

/** Gün 15: yönetici işlemleri (backend: `@PreAuthorize("hasRole('ADMIN')")`, müşteri 403 alır). */
export interface AdminService {
  /** Gün 18: IBAN ya da kullanıcı adı parçası (en az 3 karakter), en fazla 20 sonuç. */
  search(query: string, signal?: AbortSignal): Promise<AdminAccount[]>;
  /** Gün 18: gerekçe zorunlu, backend denetim kaydına yazar. */
  freeze(iban: string, reason: string): Promise<Account>;
  unfreeze(iban: string, reason: string): Promise<Account>;
}

export class HttpAdminService implements AdminService {
  readonly #http: HttpClient;

  constructor(http: HttpClient) {
    this.#http = http;
  }

  search(query: string, signal?: AbortSignal): Promise<AdminAccount[]> {
    return this.#http.request('GET', Endpoints.admin.accounts, {
      schema: AdminAccountListSchema,
      query: { query },
      signal,
    });
  }

  freeze(iban: string, reason: string): Promise<Account> {
    return this.#http.request('POST', Endpoints.admin.freeze(iban), {
      schema: AccountSchema,
      body: { reason },
    });
  }

  unfreeze(iban: string, reason: string): Promise<Account> {
    return this.#http.request('POST', Endpoints.admin.unfreeze(iban), {
      schema: AccountSchema,
      body: { reason },
    });
  }
}
