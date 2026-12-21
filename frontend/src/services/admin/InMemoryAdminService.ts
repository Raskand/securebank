import type { Account } from '../../domain/account';
import { ADMIN_SEARCH_MIN, type AdminAccount } from '../../domain/admin';
import { IbanSchema } from '../../domain/iban';
import { mockSession } from '../../mocks/session';
import type { AccountService } from '../accounts/AccountService';
import { ApiError } from '../http/errors';
import type { AdminService } from './AdminService';

/** HTTP'siz sahte yönetici servisi: rol kontrolü backend gibi burada da (ADMIN değilse 403). */
export class InMemoryAdminService implements AdminService {
  readonly #accounts: AccountService;
  readonly #status = new Map<string, Account['status']>();

  constructor(accounts: AccountService) {
    this.#accounts = accounts;
  }

  async search(query: string): Promise<AdminAccount[]> {
    this.#requireAdmin();
    const term = query.trim();
    if (term.length < ADMIN_SEARCH_MIN) return [];
    const iban = term.replace(/\s+/g, '').toUpperCase();
    const user = term.toLowerCase();
    return (await this.#accounts.list())
      .filter((a) => a.iban.includes(iban) || a.ownerName.toLowerCase().includes(user))
      .map((a) => ({
        id: a.id,
        iban: a.iban,
        ownerUsername: a.ownerName,
        currency: a.currency,
        status: this.#status.get(a.iban) ?? a.status,
      }));
  }

  freeze(iban: string): Promise<Account> {
    return this.#set(iban, 'FROZEN');
  }

  unfreeze(iban: string): Promise<Account> {
    return this.#set(iban, 'ACTIVE');
  }

  #requireAdmin() {
    if (mockSession.get()?.role !== 'ADMIN') {
      throw new ApiError(403, { code: 'FORBIDDEN', detail: 'Bu işlem için yetkin yok.' });
    }
  }

  async #set(iban: string, status: Account['status']): Promise<Account> {
    this.#requireAdmin();
    const account = await this.#accounts.getByIban(IbanSchema.parse(iban));
    this.#status.set(account.iban, status);
    return { ...account, status };
  }
}
