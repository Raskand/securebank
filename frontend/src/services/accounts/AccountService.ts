import {
  AccountListSchema,
  AccountSchema,
  AccountSummaryListSchema,
  type Account,
  type AccountSummary,
} from '../../domain/account';
import type { Iban } from '../../domain/iban';
import { StatementSchema, type DateRange, type Statement } from '../../domain/statement';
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
  /** Tarih aralığına göre ekstre (toplamlar ve en yüksek 5 işlem backend'de hesaplanır). */
  getStatement(iban: Iban, range: DateRange, signal?: AbortSignal): Promise<Statement>;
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

  getStatement(iban: Iban, range: DateRange, signal?: AbortSignal): Promise<Statement> {
    return this.#http.request('GET', Endpoints.accounts.statement(iban), {
      schema: StatementSchema,
      query: { from: range.from, to: range.to },
      signal,
    });
  }
}
