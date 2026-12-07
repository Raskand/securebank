import {
  AccountListSchema,
  AccountSchema,
  AccountSummaryListSchema,
  type Account,
  type AccountSummary,
} from '../../domain/account';
import type { Iban } from '../../domain/iban';
import { TransactionListSchema, type Transaction } from '../../domain/transaction';
import { Endpoints } from '../http/endpoints';
import type { HttpClient } from '../http/HttpClient';

/** Bileşenlerin bildiği tek şey bu arayüz. Gerçek mi sahte mi, container karar verir. */
export interface AccountService {
  list(signal?: AbortSignal): Promise<Account[]>;
  /** Para birimi bazında toplamlar (toplamı backend hesaplar). */
  summary(signal?: AbortSignal): Promise<AccountSummary[]>;
  getByIban(iban: Iban, signal?: AbortSignal): Promise<Account>;
  /** Hesabın işlemleri, en yeniden eskiye. */
  listTransactions(iban: Iban, signal?: AbortSignal): Promise<Transaction[]>;
}

export class HttpAccountService implements AccountService {
  readonly #http: HttpClient;

  constructor(http: HttpClient) {
    this.#http = http;
  }

  list(signal?: AbortSignal): Promise<Account[]> {
    return this.#http.request('GET', Endpoints.accounts.list, {
      schema: AccountListSchema,
      signal,
    });
  }

  getByIban(iban: Iban, signal?: AbortSignal): Promise<Account> {
    return this.#http.request('GET', Endpoints.accounts.detail(iban), {
      schema: AccountSchema,
      signal,
    });
  }

  listTransactions(iban: Iban, signal?: AbortSignal): Promise<Transaction[]> {
    return this.#http.request('GET', Endpoints.accounts.transactions(iban), {
      schema: TransactionListSchema,
      signal,
    });
  }

  summary(signal?: AbortSignal): Promise<AccountSummary[]> {
    return this.#http.request('GET', Endpoints.accounts.summary, {
      schema: AccountSummaryListSchema,
      signal,
    });
  }
}
