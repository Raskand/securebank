import {
  AccountListSchema,
  AccountSchema,
  AccountSummaryListSchema,
  type Account,
  type AccountSummary,
  type OpenAccountRequest,
  AccountLimitsSchema,
  type AccountLimits,
  MonthlySummarySchema,
  type MonthlySummary,
} from '../../domain/account';
import type { Iban } from '../../domain/iban';
import { StatementSchema, type DateRange, type Statement } from '../../domain/statement';
import {
  TransactionPageSchema,
  type TransactionPage,
  type TransactionPageQuery,
} from '../../domain/transaction';
import { Endpoints } from '../http/endpoints';
import type { HttpClient } from '../http/HttpClient';

/** Bileşenlerin bildiği tek şey bu arayüz. Gerçek mi sahte mi, container karar verir. */
export interface AccountService {
  list(signal?: AbortSignal): Promise<Account[]>;
  /** Para birimi bazında toplamlar (toplamı backend hesaplar). */
  summary(signal?: AbortSignal): Promise<AccountSummary[]>;
  getByIban(iban: Iban, signal?: AbortSignal): Promise<Account>;
  /** Gün 11: hesabın işlemleri, sunucu tarafında sayfalı ve sıralı. */
  listTransactions(
    iban: Iban,
    query: TransactionPageQuery,
    signal?: AbortSignal,
  ): Promise<TransactionPage>;
  /** Tarih aralığına göre ekstre (toplamlar ve en yüksek 5 işlem backend'de hesaplanır). */
  getStatement(iban: Iban, range: DateRange, signal?: AbortSignal): Promise<Statement>;
  /** Gün 8: yeni hesap (201). */
  open(request: OpenAccountRequest): Promise<Account>;
  /** Gün 12: günlük limit durumu. */
  getLimits(iban: Iban, signal?: AbortSignal): Promise<AccountLimits>;
  /** Gün 12: aylık özet; month YYYY-MM. */
  getMonthlySummary(iban: Iban, month: string, signal?: AbortSignal): Promise<MonthlySummary>;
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

  listTransactions(
    iban: Iban,
    query: TransactionPageQuery,
    signal?: AbortSignal,
  ): Promise<TransactionPage> {
    return this.#http.request('GET', Endpoints.accounts.transactions(iban), {
      schema: TransactionPageSchema,
      // Spring Data Pageable sözleşmesi: page (0'dan), size, sort=alan,yön
      query: {
        page: String(query.page),
        size: String(query.size),
        sort: `${query.sort.field},${query.sort.direction}`,
        ...(query.from ? { from: query.from } : {}),
        ...(query.to ? { to: query.to } : {}),
      },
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

  open(request: OpenAccountRequest): Promise<Account> {
    return this.#http.request('POST', Endpoints.accounts.open, {
      body: request,
      schema: AccountSchema,
    });
  }

  getLimits(iban: Iban, signal?: AbortSignal): Promise<AccountLimits> {
    return this.#http.request('GET', Endpoints.accounts.limits(iban), {
      schema: AccountLimitsSchema,
      signal,
    });
  }

  getMonthlySummary(iban: Iban, month: string, signal?: AbortSignal): Promise<MonthlySummary> {
    return this.#http.request('GET', Endpoints.accounts.monthlySummary(iban), {
      schema: MonthlySummarySchema,
      query: { month },
      signal,
    });
  }
}
