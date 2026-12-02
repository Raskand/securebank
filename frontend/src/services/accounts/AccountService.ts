import { AccountListSchema, AccountSchema, type Account } from '../../domain/account';
import type { Iban } from '../../domain/iban';
import type { HttpClient } from '../http/HttpClient';

/** Bileşenlerin bildiği tek şey bu arayüz. Gerçek mi sahte mi, container karar verir. */
export interface AccountService {
  list(signal?: AbortSignal): Promise<Account[]>;
  getByIban(iban: Iban, signal?: AbortSignal): Promise<Account>;
}

export class HttpAccountService implements AccountService {
  readonly #http: HttpClient;

  constructor(http: HttpClient) {
    this.#http = http;
  }

  list(signal?: AbortSignal): Promise<Account[]> {
    return this.#http.request('GET', '/accounts', { schema: AccountListSchema, signal });
  }

  getByIban(iban: Iban, signal?: AbortSignal): Promise<Account> {
    return this.#http.request('GET', `/accounts/${encodeURIComponent(iban)}`, {
      schema: AccountSchema,
      signal,
    });
  }
}
