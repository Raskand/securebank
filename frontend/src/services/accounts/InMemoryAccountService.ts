import { AccountListSchema, type Account } from '../../domain/account';
import type { Iban } from '../../domain/iban';
import { ApiError } from '../http/errors';
import { delay } from '../mock/delay';
import type { AccountService } from './AccountService';

/**
 * Backend hazır olana kadar (Gün 9) sahte veri. Seed verisi de şemadan geçirilir:
 * sahte veri sözleşmeye uymuyorsa uygulama açılışta patlar, sessizce yanlış veri göstermez.
 */
const SEED: Account[] = AccountListSchema.parse([
  {
    id: '2f1c6c1e-3a52-4c8e-9a51-1f8d4a7c9b01',
    iban: 'TR33 0006 1005 1978 6457 8413 26',
    ownerName: 'Aras Kandemir',
    currency: 'TRY',
    balance: { amount: '125430.75', currency: 'TRY' },
    status: 'ACTIVE',
  },
  {
    id: '7b9e2d44-1c0f-4f7a-8e3b-6a2c5d9e0f12',
    iban: 'TR56 0001 0012 3456 7890 1234 56',
    ownerName: 'Aras Kandemir',
    currency: 'USD',
    balance: { amount: '3200.00', currency: 'USD' },
    status: 'ACTIVE',
  },
  {
    id: 'c4a8f0b2-9d61-4e3c-b7a5-2e1f8c6d4a93',
    iban: 'TR12 0004 6000 1188 8000 0123 45',
    ownerName: 'Aras Kandemir',
    currency: 'EUR',
    balance: { amount: '0.00', currency: 'EUR' },
    status: 'FROZEN',
  },
]);

export class InMemoryAccountService implements AccountService {
  readonly #accounts: readonly Account[];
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
}
