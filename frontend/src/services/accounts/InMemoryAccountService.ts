import {
  AccountListSchema,
  AccountSchema,
  type Account,
  type AccountSummary,
  type OpenAccountRequest,
  type AccountLimits,
  type MonthlySummary,
} from '../../domain/account';
import { computeLimits, computeMonthlySummary } from '../../mocks/limits';
import { generateTrIban } from '../../mocks/iban';
import { summarize } from '../../mocks/summary';
import { buildStatement } from '../../mocks/statement';
import type { DateRange, Statement } from '../../domain/statement';
import {
  TransactionListSchema,
  type Transaction,
  type TransactionPage,
  type TransactionPageQuery,
} from '../../domain/transaction';
import { pageTransactions } from '../../mocks/transactionPage';
import { seedAccounts, seedTransactions } from '../../mocks/data';
import type { Iban } from '../../domain/iban';
import { ApiError } from '../http/errors';
import { delay } from '../mock/delay';
import type { AccountService } from './AccountService';

/**
 * HTTP'siz sahte servis (API_MODE=mock, birim testleri). Seed, MSW ile ORTAK (mocks/data.ts):
 * iki sahte backend aynı veriyi gösterir. Seed şemadan geçirilir; sözleşmeye uymayan sahte veri açılışta patlar.
 */
const SEED: Account[] = AccountListSchema.parse(seedAccounts);
const SEED_TX: Transaction[] = TransactionListSchema.parse(seedTransactions);

export class InMemoryAccountService implements AccountService {
  #accounts: readonly Account[];
  readonly #latencyMs: number;

  constructor(options: { latencyMs?: number; accounts?: readonly Account[] } = {}) {
    this.#latencyMs = options.latencyMs ?? 0;
    this.#accounts = options.accounts ?? SEED;
  }

  async list(signal?: AbortSignal): Promise<Account[]> {
    await delay(this.#latencyMs, signal);
    return [...this.#accounts];
  }

  async getByIban(iban: Iban, signal?: AbortSignal): Promise<Account> {
    await delay(this.#latencyMs, signal);
    const account = this.#accounts.find((a) => a.iban === iban);
    if (!account) {
      throw new ApiError(404, { title: 'Hesap bulunamadı', code: 'ACCOUNT_NOT_FOUND' });
    }
    return account;
  }

  async listTransactions(
    iban: Iban,
    query: TransactionPageQuery,
    signal?: AbortSignal,
  ): Promise<TransactionPage> {
    const account = await this.getByIban(iban, signal);
    return pageTransactions(account, SEED_TX, query);
  }

  async summary(signal?: AbortSignal): Promise<AccountSummary[]> {
    await delay(this.#latencyMs, signal);
    return summarize(this.#accounts);
  }

  async getStatement(iban: Iban, range: DateRange, signal?: AbortSignal): Promise<Statement> {
    const account = await this.getByIban(iban, signal);
    return buildStatement(account, SEED_TX, range);
  }

  async open(request: OpenAccountRequest): Promise<Account> {
    await delay(this.#latencyMs);
    const account = AccountSchema.parse({
      id: crypto.randomUUID(),
      iban: generateTrIban(),
      ownerName: this.#accounts[0]?.ownerName ?? 'Aras Kandemir',
      currency: request.currency,
      balance: { amount: '0.00', currency: request.currency },
      status: 'ACTIVE',
    });
    this.#accounts = [...this.#accounts, account];
    return account;
  }

  async getLimits(iban: Iban, signal?: AbortSignal): Promise<AccountLimits> {
    return computeLimits(await this.getByIban(iban, signal), SEED_TX);
  }

  async getMonthlySummary(
    iban: Iban,
    month: string,
    signal?: AbortSignal,
  ): Promise<MonthlySummary> {
    return computeMonthlySummary(await this.getByIban(iban, signal), SEED_TX, month);
  }
}
