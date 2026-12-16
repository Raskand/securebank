import { AccountSchema, type Account } from '../../domain/account';
import { Endpoints } from '../http/endpoints';
import type { HttpClient } from '../http/HttpClient';

/** Gün 15: yönetici işlemleri (backend: `@PreAuthorize("hasRole('ADMIN')")`, müşteri 403 alır). */
export interface AdminService {
  freeze(iban: string): Promise<Account>;
  unfreeze(iban: string): Promise<Account>;
}

export class HttpAdminService implements AdminService {
  readonly #http: HttpClient;

  constructor(http: HttpClient) {
    this.#http = http;
  }

  freeze(iban: string): Promise<Account> {
    return this.#http.request('POST', Endpoints.admin.freeze(iban), { schema: AccountSchema });
  }

  unfreeze(iban: string): Promise<Account> {
    return this.#http.request('POST', Endpoints.admin.unfreeze(iban), { schema: AccountSchema });
  }
}
